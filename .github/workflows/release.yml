name: Build & Publish Release APK

on:
  release:
    types: [created, published]

permissions:
  contents: write

concurrency:
  group: release-${{ github.event.release.id }}
  cancel-in-progress: false

jobs:
  build-apk:
    if: (github.event.action == 'created' && github.event.release.draft == true) || (github.event.action == 'published' && github.event.release.draft == false)
    runs-on: ubuntu-latest

    steps:
      - name: Check if APK asset is already attached
        id: check_asset
        env:
          GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}
          REPO: ${{ github.repository }}
          RELEASE_ID: ${{ github.event.release.id }}
        run: |
          HAS_APK=$(curl -fsSL \
            -H "Authorization: Bearer $GH_TOKEN" \
            -H "Accept: application/vnd.github+json" \
            "https://api.github.com/repos/$REPO/releases/$RELEASE_ID/assets" | python3 -c '
          import json, sys
          assets = json.load(sys.stdin)
          print("true" if any(a.get("name") == "app-release.apk" for a in assets) else "false")
          ')
          echo "has_apk=$HAS_APK" >> "$GITHUB_OUTPUT"

      - name: Checkout repository
        if: steps.check_asset.outputs.has_apk != 'true'
        uses: actions/checkout@v4
        with:
          ref: ${{ github.event.release.draft && github.event.release.target_commitish || github.event.release.tag_name }}
          fetch-depth: 0

      - name: Set up JDK 17
        if: steps.check_asset.outputs.has_apk != 'true'
        uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: "17"

      - name: Decode Keystore from Secret
        if: steps.check_asset.outputs.has_apk != 'true'
        env:
          KEYSTORE_BASE64: ${{ secrets.KEYSTORE_BASE64 }}
          STORE_PASSWORD: ${{ secrets.STORE_PASSWORD }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
        run: |
          if [ -z "$KEYSTORE_BASE64" ] || [ -z "$STORE_PASSWORD" ] || [ -z "$KEY_PASSWORD" ]; then
            echo "::error::One or more signing secrets are empty. Check Repository secrets in Settings -> Secrets and variables -> Actions."
            exit 1
          fi
          printf '%s' "$KEYSTORE_BASE64" | tr -d '\n\r ' | base64 -d > app/tasky-release.jks

      - name: Setup Gradle
        if: steps.check_asset.outputs.has_apk != 'true'
        uses: gradle/actions/setup-gradle@v4

      - name: Build Signed Release APK
        if: steps.check_asset.outputs.has_apk != 'true'
        run: |
          chmod +x gradlew
          ./gradlew assembleRelease -x lintVitalRelease --no-daemon
        env:
          STORE_PASSWORD: ${{ secrets.STORE_PASSWORD }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}

      - name: Clean up temporary keystore
        if: always()
        run: rm -f app/tasky-release.jks

      - name: Attach signed APK to GitHub Release (Draft or Published)
        if: steps.check_asset.outputs.has_apk != 'true'
        env:
          GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}
          REPO: ${{ github.repository }}
          RELEASE_ID: ${{ github.event.release.id }}
        run: |
          APK_PATH="app/build/outputs/apk/release/app-release.apk"
          if [ ! -f "$APK_PATH" ]; then
            echo "::error::Signed APK not found at $APK_PATH"
            exit 1
          fi

          curl -fsSL \
            -X POST \
            -H "Authorization: Bearer $GH_TOKEN" \
            -H "Accept: application/vnd.github+json" \
            -H "Content-Type: application/vnd.android.package-archive" \
            --data-binary @"$APK_PATH" \
            "https://uploads.github.com/repos/$REPO/releases/$RELEASE_ID/assets?name=app-release.apk" > /dev/null

  update-version-manifest:
    needs: build-apk
    if: github.event.action == 'published' && github.event.release.draft == false
    runs-on: ubuntu-latest

    steps:
      - name: Checkout default branch
        uses: actions/checkout@v4
        with:
          ref: ${{ github.event.repository.default_branch }}
          fetch-depth: 0

      - name: Update version.json or version_beta.json
        env:
          TAG_NAME: ${{ github.event.release.tag_name }}
          IS_PRERELEASE: ${{ github.event.release.prerelease }}
          RELEASE_BODY: ${{ github.event.release.body }}
          REPO: ${{ github.repository }}
          DEFAULT_BRANCH: ${{ github.event.repository.default_branch }}
        run: |
          git fetch origin tag "$TAG_NAME" --no-tags || true

          TARGET_JSON=$(python3 - <<'PY'
          import json
          import os
          import re
          import subprocess

          tag_name = os.environ["TAG_NAME"].strip()
          is_prerelease = os.environ.get("IS_PRERELEASE", "false").lower() == "true"
          release_body = (os.environ.get("RELEASE_BODY") or "").strip()
          force_update = "[force]" in release_body.lower()
          repo = os.environ["REPO"]
          changelog = release_body or f"• Release {tag_name}"

          try:
              gradle_text = subprocess.check_output(
                  ["git", "show", f"{tag_name}:app/build.gradle.kts"],
                  stderr=subprocess.DEVNULL,
                  text=True,
              )
          except Exception:
              with open("app/build.gradle.kts", "r", encoding="utf-8") as f:
                  gradle_text = f.read()

          code_match = re.search(r"versionCode\s*=\s*(\d+)", gradle_text)
          name_match = re.search(r'versionName\s*=\s*"([^"]+)"', gradle_text)

          version_code = int(code_match.group(1)) if code_match else 1
          version_name = name_match.group(1) if name_match else (tag_name.lstrip("vV") or "1.0")

          target_file = "version_beta.json" if is_prerelease else "version.json"

          payload = {
              "latestVersionCode": version_code,
              "latestVersionName": version_name,
              "apkUrl": f"https://github.com/{repo}/releases/download/{tag_name}/app-release.apk",
              "changelog": changelog,
              "forceUpdate": force_update,
              "isPrerelease": is_prerelease,
          }

          with open(target_file, "w", encoding="utf-8") as f:
              json.dump(payload, f, indent=2, ensure_ascii=False)
              f.write("\n")

          print(target_file)
          PY
          )

          git config user.name "github-actions[bot]"
          git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
          git add "$TARGET_JSON"
          if ! git diff --cached --quiet; then
            git commit -m "chore: update ${TARGET_JSON} for ${TAG_NAME} [skip ci]"
            git push origin "$DEFAULT_BRANCH"
          fi
