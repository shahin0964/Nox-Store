package com.nox.store.ui.play

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EmojiObjects
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.ui.graphics.vector.ImageVector
import com.nox.store.data.model.AppItem

data class PlayCategory(val name: String, val icon: ImageVector)

/** The same category list Google Play uses for Apps and Games. */
object PlayCategories {

    val apps: List<PlayCategory> = listOf(
        PlayCategory("Art & Design", Icons.Rounded.Palette),
        PlayCategory("Auto & Vehicles", Icons.Rounded.DirectionsCar),
        PlayCategory("Beauty", Icons.Rounded.Face),
        PlayCategory("Books & Reference", Icons.Rounded.MenuBook),
        PlayCategory("Business", Icons.Rounded.BusinessCenter),
        PlayCategory("Comics", Icons.Rounded.SentimentSatisfied),
        PlayCategory("Communication", Icons.Rounded.Chat),
        PlayCategory("Dating", Icons.Rounded.Favorite),
        PlayCategory("Education", Icons.Rounded.School),
        PlayCategory("Entertainment", Icons.Rounded.Movie),
        PlayCategory("Events", Icons.Rounded.Event),
        PlayCategory("Finance", Icons.Rounded.AccountBalance),
        PlayCategory("Food & Drink", Icons.Rounded.Restaurant),
        PlayCategory("Health & Fitness", Icons.Rounded.FitnessCenter),
        PlayCategory("House & Home", Icons.Rounded.Home),
        PlayCategory("Libraries & Demo", Icons.Rounded.Code),
        PlayCategory("Lifestyle", Icons.Rounded.LocalFlorist),
        PlayCategory("Maps & Navigation", Icons.Rounded.Map),
        PlayCategory("Medical", Icons.Rounded.LocalHospital),
        PlayCategory("Music & Audio", Icons.Rounded.MusicNote),
        PlayCategory("News & Magazines", Icons.Rounded.Article),
        PlayCategory("Parenting", Icons.Rounded.ChildCare),
        PlayCategory("Personalization", Icons.Rounded.Wallpaper),
        PlayCategory("Photography", Icons.Rounded.PhotoCamera),
        PlayCategory("Productivity", Icons.Rounded.CheckCircle),
        PlayCategory("Shopping", Icons.Rounded.ShoppingCart),
        PlayCategory("Social", Icons.Rounded.People),
        PlayCategory("Sports", Icons.Rounded.SportsSoccer),
        PlayCategory("Tools", Icons.Rounded.Build),
        PlayCategory("Travel & Local", Icons.Rounded.Flight),
        PlayCategory("Video Players & Editors", Icons.Rounded.VideoLibrary),
        PlayCategory("Weather", Icons.Rounded.WbSunny)
    )

    val games: List<PlayCategory> = listOf(
        PlayCategory("Action", Icons.Rounded.SportsEsports),
        PlayCategory("Adventure", Icons.Rounded.Explore),
        PlayCategory("Arcade", Icons.Rounded.VideogameAsset),
        PlayCategory("Board", Icons.Rounded.Casino),
        PlayCategory("Card", Icons.Rounded.Style),
        PlayCategory("Casino", Icons.Rounded.Casino),
        PlayCategory("Casual", Icons.Rounded.SentimentSatisfied),
        PlayCategory("Educational", Icons.Rounded.School),
        PlayCategory("Music", Icons.Rounded.MusicNote),
        PlayCategory("Puzzle", Icons.Rounded.Extension),
        PlayCategory("Racing", Icons.Rounded.Speed),
        PlayCategory("Role Playing", Icons.Rounded.Security),
        PlayCategory("Simulation", Icons.Rounded.Science),
        PlayCategory("Sports", Icons.Rounded.SportsSoccer),
        PlayCategory("Strategy", Icons.Rounded.EmojiObjects),
        PlayCategory("Trivia", Icons.Rounded.QuestionAnswer),
        PlayCategory("Word", Icons.Rounded.Spellcheck)
    )

    private val gameNames = games.map { normalize(it.name) }.toSet()

    /** Old Nox categories → Play categories. */
    private val aliases = mapOf(
        "development" to "Libraries & Demo",
        "developer tools" to "Libraries & Demo",
        "utilities" to "Tools",
        "utility" to "Tools",
        "network" to "Tools",
        "messaging" to "Communication",
        "business tools" to "Business",
        "music" to "Music & Audio",
        "video" to "Video Players & Editors",
        "news" to "News & Magazines",
        "books" to "Books & Reference",
        "health" to "Health & Fitness",
        "travel" to "Travel & Local",
        "maps" to "Maps & Navigation",
        "food" to "Food & Drink",
        "art" to "Art & Design",
        "auto" to "Auto & Vehicles"
    )

    fun normalize(name: String): String =
        name.lowercase().replace("&", "and").replace(Regex("[^a-z0-9]+"), " ").trim()

    /** Play category name for this app (falls back to its own category text). */
    fun categoryOf(app: AppItem): String {
        val raw = app.category.trim().removePrefix("Game ").removePrefix("Games ").trim()
        val n = normalize(raw)
        (apps + games).firstOrNull { normalize(it.name) == n }?.let { return it.name }
        aliases[raw.lowercase()]?.let { return it }
        return raw.ifBlank { "Tools" }
    }

    fun isGame(app: AppItem): Boolean {
        val c = app.category.trim().lowercase()
        if (c == "game" || c == "games" || c.startsWith("game ") || c.startsWith("games ")) return true
        // "Music" / "Sports" / "Educational" alone are ambiguous: treat as game only when the
        // name doesn't exist in the Apps list.
        val n = normalize(app.category)
        val isAppCategory = apps.any { normalize(it.name) == n }
        return !isAppCategory && n in gameNames
    }

    fun iconFor(name: String): ImageVector =
        (apps + games).firstOrNull { normalize(it.name) == normalize(name) }?.icon ?: Icons.Rounded.Apps
}
