package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "categories",
    indices = [Index(value = ["name"], unique = true)]
)
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val colorHex: String,
    val iconName: String
)

object DefaultCategories {
    const val STATIC_CATEGORY_NAME = "Static"
    const val STATIC_COLOR_HEX = "#607D8B"
    const val STATIC_ICON_NAME = "push_pin"

    val removedNames = listOf("Medicine", "Gaming", "medicine", "gaming", "Drink", "drink")

    val staticCategory = Category(
        name = STATIC_CATEGORY_NAME,
        colorHex = STATIC_COLOR_HEX,
        iconName = STATIC_ICON_NAME
    )

    val list = listOf(
        staticCategory,
        Category(name = "Personal", colorHex = "#4CAF50", iconName = "person"),
        Category(name = "Work", colorHex = "#FF9800", iconName = "work"),
        Category(name = "Study", colorHex = "#2196F3", iconName = "school"),
        Category(name = "Meeting", colorHex = "#E91E63", iconName = "groups"),
        Category(name = "Bills", colorHex = "#F44336", iconName = "receipt_long"),
        Category(name = "Shopping", colorHex = "#3F51B5", iconName = "shopping_cart"),
        Category(name = "Travel", colorHex = "#009688", iconName = "flight"),
        Category(name = "Birthday", colorHex = "#FFEB3B", iconName = "cake"),
        Category(name = "Health", colorHex = "#8BC34A", iconName = "favorite"),
        Category(name = "Gym", colorHex = "#FF5722", iconName = "fitness_center"),
        Category(name = "Drink Water", colorHex = "#29B6F6", iconName = "local_drink"),
        Category(name = "Video", colorHex = "#FF1744", iconName = "play_circle")
    )

    fun isReservedCategory(name: String): Boolean {
        return name.trim().equals(STATIC_CATEGORY_NAME, ignoreCase = true)
    }

    private val orderMap: Map<String, Int> = list
        .mapIndexed { index, cat -> cat.name.lowercase() to index }
        .toMap()

    fun sortCategories(categories: List<Category>): List<Category> {
        return categories
            .distinctBy { it.name.trim().lowercase() }
            .sortedWith(
                compareBy<Category>(
                    { if (isReservedCategory(it.name)) -1 else (orderMap[it.name.trim().lowercase()] ?: Int.MAX_VALUE) },
                    { it.id }
                )
            )
    }
}
