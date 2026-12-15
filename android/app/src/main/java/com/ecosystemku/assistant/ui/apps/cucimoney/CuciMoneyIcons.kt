package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BakeryDining
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.DirectionsBoat
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Fastfood
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Icecream
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.outlined.LocalPizza
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Power
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SportsBasketball
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.ui.graphics.vector.ImageVector
import com.ecosystemku.assistant.data.local.CuciAccountEntity

data class CuciIconDef(
    val key: String,
    val label: String,
    val icon: ImageVector
)

data class CuciIconGroup(
    val label: String,
    val groupIcon: ImageVector,
    val icons: List<CuciIconDef>
)

data class CuciAccountTypeDef(
    val id: String,
    val label: String,
    val iconKey: String,
    val icon: ImageVector,
    val group: String
)

data class CuciSvIconItem(
    val key: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Curated Material Icons registry and backward-compatible legacy emoji resolver
 * for CuciMoney+ accounts, categories, members, and wishlist pots.
 */
object CuciMoneyIcons {

    val ACCOUNT_TYPES = listOf(
        CuciAccountTypeDef("cash", "Tunai", "payments", Icons.Outlined.Payments, "Tunai"),
        CuciAccountTypeDef("bank", "Bank", "bank", Icons.Outlined.AccountBalance, "Bank"),
        CuciAccountTypeDef("ewallet", "E-Wallet", "smartphone", Icons.Outlined.Smartphone, "Akun Virtual"),
        CuciAccountTypeDef("digital", "Digital", "store", Icons.Outlined.Storefront, "Akun Virtual"),
        CuciAccountTypeDef("credit", "Kredit", "credit_card", Icons.Outlined.CreditCard, "Kredit"),
        CuciAccountTypeDef("investment", "Investasi", "trending_up", Icons.AutoMirrored.Outlined.TrendingUp, "Investasi")
    )

    val ACC_TYPE_ICON_MAP: Map<String, ImageVector> = mapOf(
        "cash" to Icons.Outlined.Payments,
        "bank" to Icons.Outlined.AccountBalance,
        "ewallet" to Icons.Outlined.Smartphone,
        "credit" to Icons.Outlined.CreditCard,
        "saving" to Icons.Outlined.Savings,
        "digital" to Icons.Outlined.Storefront,
        "investment" to Icons.AutoMirrored.Outlined.TrendingUp
    )

    val ACC_ICON_GROUPS = listOf(
        CuciIconGroup(
            label = "Uang & Bank",
            groupIcon = Icons.Outlined.AccountBalance,
            icons = listOf(
                CuciIconDef("wallet", "Dompet", Icons.Outlined.AccountBalanceWallet),
                CuciIconDef("payments", "Tunai", Icons.Outlined.Payments),
                CuciIconDef("dollar", "Dolar", Icons.Outlined.AttachMoney),
                CuciIconDef("bank", "Bank", Icons.Outlined.AccountBalance),
                CuciIconDef("credit_card", "Kartu Kredit", Icons.Outlined.CreditCard),
                CuciIconDef("savings", "Tabungan", Icons.Outlined.Savings),
                CuciIconDef("trending_up", "Naik", Icons.AutoMirrored.Outlined.TrendingUp),
                CuciIconDef("trending_down", "Turun", Icons.AutoMirrored.Outlined.TrendingDown),
                CuciIconDef("bar_chart", "Grafik", Icons.Outlined.BarChart),
                CuciIconDef("show_chart", "Saham", Icons.Outlined.ShowChart),
                CuciIconDef("receipt", "Tagihan", Icons.Outlined.ReceiptLong)
            )
        ),
        CuciIconGroup(
            label = "Digital & E-Wallet",
            groupIcon = Icons.Outlined.Smartphone,
            icons = listOf(
                CuciIconDef("smartphone", "HP", Icons.Outlined.Smartphone),
                CuciIconDef("phone_android", "Perangkat", Icons.Outlined.PhoneAndroid),
                CuciIconDef("laptop", "Laptop", Icons.Outlined.LaptopMac),
                CuciIconDef("store", "Toko Digital", Icons.Outlined.Storefront),
                CuciIconDef("shopping_cart", "Keranjang", Icons.Outlined.ShoppingCart),
                CuciIconDef("wifi", "Internet", Icons.Outlined.Wifi),
                CuciIconDef("bolt", "Kilat", Icons.Outlined.Bolt),
                CuciIconDef("power", "Listrik", Icons.Outlined.Power),
                CuciIconDef("battery", "Baterai", Icons.Outlined.BatteryChargingFull),
                CuciIconDef("public", "Global", Icons.Outlined.Public)
            )
        ),
        CuciIconGroup(
            label = "Tas, Properti & Kendaraan",
            groupIcon = Icons.Outlined.Home,
            icons = listOf(
                CuciIconDef("business_center", "Koper Kerja", Icons.Outlined.BusinessCenter),
                CuciIconDef("work", "Kerja", Icons.Outlined.WorkOutline),
                CuciIconDef("shopping_bag", "Tas Belanja", Icons.Outlined.ShoppingBag),
                CuciIconDef("luggage", "Koper", Icons.Outlined.Luggage),
                CuciIconDef("folder", "Arsip", Icons.Outlined.Folder),
                CuciIconDef("inventory", "Kotak", Icons.Outlined.Inventory2),
                CuciIconDef("home", "Rumah", Icons.Outlined.Home),
                CuciIconDef("apartment", "Apartemen", Icons.Outlined.Apartment),
                CuciIconDef("car", "Mobil", Icons.Outlined.DirectionsCar),
                CuciIconDef("motorcycle", "Motor", Icons.Outlined.TwoWheeler),
                CuciIconDef("bike", "Sepeda", Icons.Outlined.DirectionsBike),
                CuciIconDef("flight", "Pesawat", Icons.Outlined.Flight)
            )
        ),
        CuciIconGroup(
            label = "Target & Lainnya",
            groupIcon = Icons.Outlined.TrackChanges,
            icons = listOf(
                CuciIconDef("target", "Target", Icons.Outlined.TrackChanges),
                CuciIconDef("trophy", "Piala", Icons.Outlined.EmojiEvents),
                CuciIconDef("star", "Bintang", Icons.Outlined.Star),
                CuciIconDef("sparkles", "Kilau", Icons.Outlined.AutoAwesome),
                CuciIconDef("gift", "Hadiah", Icons.Outlined.CardGiftcard),
                CuciIconDef("shield", "Proteksi", Icons.Outlined.Shield),
                CuciIconDef("lock", "Kunci", Icons.Outlined.Lock),
                CuciIconDef("key", "Akses", Icons.Outlined.Key)
            )
        )
    )

    val CAT_ICON_GROUPS = listOf(
        CuciIconGroup(
            label = "Makanan & Minuman",
            groupIcon = Icons.Outlined.Restaurant,
            icons = listOf(
                CuciIconDef("restaurant", "Makanan", Icons.Outlined.Restaurant),
                CuciIconDef("fastfood", "Cepat Saji", Icons.Outlined.Fastfood),
                CuciIconDef("pizza", "Pizza", Icons.Outlined.LocalPizza),
                CuciIconDef("bakery", "Roti", Icons.Outlined.BakeryDining),
                CuciIconDef("cake", "Kue", Icons.Outlined.Cake),
                CuciIconDef("icecream", "Es Krim", Icons.Outlined.Icecream),
                CuciIconDef("coffee", "Kopi", Icons.Outlined.Coffee),
                CuciIconDef("cafe", "Kafe", Icons.Outlined.LocalCafe),
                CuciIconDef("bar", "Minuman", Icons.Outlined.LocalBar)
            )
        ),
        CuciIconGroup(
            label = "Transportasi & Perjalanan",
            groupIcon = Icons.Outlined.DirectionsCar,
            icons = listOf(
                CuciIconDef("car", "Mobil", Icons.Outlined.DirectionsCar),
                CuciIconDef("motorcycle", "Motor", Icons.Outlined.TwoWheeler),
                CuciIconDef("bus", "Bus", Icons.Outlined.DirectionsBus),
                CuciIconDef("train", "Kereta", Icons.Outlined.Train),
                CuciIconDef("bike", "Sepeda", Icons.Outlined.DirectionsBike),
                CuciIconDef("boat", "Kapal", Icons.Outlined.DirectionsBoat),
                CuciIconDef("flight", "Pesawat", Icons.Outlined.Flight),
                CuciIconDef("gas", "BBM", Icons.Outlined.LocalGasStation),
                CuciIconDef("parking", "Parkir", Icons.Outlined.LocalParking),
                CuciIconDef("luggage", "Wisata", Icons.Outlined.Luggage),
                CuciIconDef("public", "Perjalanan", Icons.Outlined.Public)
            )
        ),
        CuciIconGroup(
            label = "Belanja & Gaya Hidup",
            groupIcon = Icons.Outlined.ShoppingBag,
            icons = listOf(
                CuciIconDef("shopping_bag", "Belanja", Icons.Outlined.ShoppingBag),
                CuciIconDef("shopping_cart", "Groceries", Icons.Outlined.ShoppingCart),
                CuciIconDef("shirt", "Pakaian", Icons.Outlined.Checkroom),
                CuciIconDef("watch", "Aksesoris", Icons.Outlined.Watch),
                CuciIconDef("glasses", "Kacamata", Icons.Outlined.Visibility),
                CuciIconDef("gift", "Hadiah", Icons.Outlined.CardGiftcard),
                CuciIconDef("sparkles", "Perawatan", Icons.Outlined.AutoAwesome),
                CuciIconDef("palette", "Kreatif", Icons.Outlined.Palette)
            )
        ),
        CuciIconGroup(
            label = "Hiburan & Olahraga",
            groupIcon = Icons.Outlined.SportsEsports,
            icons = listOf(
                CuciIconDef("gamepad", "Game", Icons.Outlined.SportsEsports),
                CuciIconDef("movie", "Film", Icons.Outlined.Movie),
                CuciIconDef("tv", "Streaming", Icons.Outlined.Tv),
                CuciIconDef("music", "Musik", Icons.Outlined.MusicNote),
                CuciIconDef("headphone", "Audio", Icons.Outlined.Headphones),
                CuciIconDef("camera", "Foto", Icons.Outlined.CameraAlt),
                CuciIconDef("soccer", "Sepak Bola", Icons.Outlined.SportsSoccer),
                CuciIconDef("basketball", "Basket", Icons.Outlined.SportsBasketball),
                CuciIconDef("fitness", "Gym", Icons.Outlined.FitnessCenter),
                CuciIconDef("run", "Lari", Icons.AutoMirrored.Outlined.DirectionsRun)
            )
        ),
        CuciIconGroup(
            label = "Kesehatan & Pendidikan",
            groupIcon = Icons.Outlined.LocalHospital,
            icons = listOf(
                CuciIconDef("health", "Kesehatan", Icons.Outlined.Medication),
                CuciIconDef("hospital", "Rumah Sakit", Icons.Outlined.LocalHospital),
                CuciIconDef("medical", "Medis", Icons.Outlined.MedicalServices),
                CuciIconDef("monitor_heart", "Jantung", Icons.Outlined.MonitorHeart),
                CuciIconDef("school", "Pendidikan", Icons.Outlined.School),
                CuciIconDef("book", "Buku", Icons.AutoMirrored.Outlined.MenuBook),
                CuciIconDef("notebook", "Catatan", Icons.Outlined.Book),
                CuciIconDef("pen", "Alat Tulis", Icons.Outlined.Create),
                CuciIconDef("psychology", "Kursus", Icons.Outlined.Psychology)
            )
        ),
        CuciIconGroup(
            label = "Tagihan, Rumah & Utilitas",
            groupIcon = Icons.Outlined.Bolt,
            icons = listOf(
                CuciIconDef("bolt", "Listrik", Icons.Outlined.Bolt),
                CuciIconDef("lightbulb", "Lampu", Icons.Outlined.Lightbulb),
                CuciIconDef("water", "Air", Icons.Outlined.WaterDrop),
                CuciIconDef("wifi", "Internet", Icons.Outlined.Wifi),
                CuciIconDef("smartphone", "Pulsa", Icons.Outlined.Smartphone),
                CuciIconDef("power", "Daya", Icons.Outlined.Power),
                CuciIconDef("home", "Rumah", Icons.Outlined.Home),
                CuciIconDef("apartment", "Sewa", Icons.Outlined.Apartment),
                CuciIconDef("furniture", "Furnitur", Icons.Outlined.Weekend),
                CuciIconDef("tool", "Perbaikan", Icons.Outlined.Construction),
                CuciIconDef("plant", "Taman", Icons.Outlined.Eco)
            )
        ),
        CuciIconGroup(
            label = "Keuangan, Kerja & Sosial",
            groupIcon = Icons.Outlined.WorkOutline,
            icons = listOf(
                CuciIconDef("work", "Gaji", Icons.Outlined.WorkOutline),
                CuciIconDef("business_center", "Bisnis", Icons.Outlined.BusinessCenter),
                CuciIconDef("laptop", "Freelance", Icons.Outlined.LaptopMac),
                CuciIconDef("code", "Teknologi", Icons.Outlined.Code),
                CuciIconDef("trending_up", "Investasi", Icons.AutoMirrored.Outlined.TrendingUp),
                CuciIconDef("payments", "Tunai", Icons.Outlined.Payments),
                CuciIconDef("dollar", "Keuangan", Icons.Outlined.AttachMoney),
                CuciIconDef("bank", "Bank", Icons.Outlined.AccountBalance),
                CuciIconDef("credit_card", "Cicilan", Icons.Outlined.CreditCard),
                CuciIconDef("savings", "Tabungan", Icons.Outlined.Savings),
                CuciIconDef("heart", "Donasi", Icons.Outlined.FavoriteBorder)
            )
        ),
        CuciIconGroup(
            label = "Lainnya",
            groupIcon = Icons.Outlined.Category,
            icons = listOf(
                CuciIconDef("pin", "Umum", Icons.Outlined.PushPin),
                CuciIconDef("category", "Kategori", Icons.Outlined.Category),
                CuciIconDef("inventory", "Paket", Icons.Outlined.Inventory2),
                CuciIconDef("receipt", "Struk", Icons.Outlined.ReceiptLong),
                CuciIconDef("calendar", "Jadwal", Icons.Outlined.CalendarToday),
                CuciIconDef("notifications", "Pengingat", Icons.Outlined.Notifications),
                CuciIconDef("key", "Kunci", Icons.Outlined.Key),
                CuciIconDef("settings", "Setelan", Icons.Outlined.Settings),
                CuciIconDef("star", "Favorit", Icons.Outlined.Star)
            )
        )
    )

    val MEMBER_ICON_GROUPS = listOf(
        CuciIconGroup(
            label = "Personal & Ekspresi",
            groupIcon = Icons.Outlined.Person,
            icons = listOf(
                CuciIconDef("person", "Saya", Icons.Outlined.Person),
                CuciIconDef("face", "Wajah", Icons.Outlined.Face),
                CuciIconDef("smile", "Senang", Icons.Outlined.SentimentSatisfied),
                CuciIconDef("star", "Bintang", Icons.Outlined.Star),
                CuciIconDef("heart", "Sayang", Icons.Outlined.FavoriteBorder),
                CuciIconDef("sparkles", "Spesial", Icons.Outlined.AutoAwesome)
            )
        ),
        CuciIconGroup(
            label = "Keluarga & Tim",
            groupIcon = Icons.Outlined.Groups,
            icons = listOf(
                CuciIconDef("group", "Pasangan", Icons.Outlined.Group),
                CuciIconDef("groups", "Keluarga", Icons.Outlined.Groups),
                CuciIconDef("home", "Rumah", Icons.Outlined.Home),
                CuciIconDef("pets", "Peliharaan", Icons.Outlined.Pets)
            )
        ),
        CuciIconGroup(
            label = "Peran & Profesi",
            groupIcon = Icons.Outlined.WorkOutline,
            icons = listOf(
                CuciIconDef("work", "Pekerja", Icons.Outlined.WorkOutline),
                CuciIconDef("business_center", "Bisnis", Icons.Outlined.BusinessCenter),
                CuciIconDef("school", "Pelajar", Icons.Outlined.School),
                CuciIconDef("code", "Developer", Icons.Outlined.Code),
                CuciIconDef("tool", "Teknisi", Icons.Outlined.Construction),
                CuciIconDef("medical", "Medis", Icons.Outlined.MedicalServices),
                CuciIconDef("brush", "Desainer", Icons.Outlined.Brush),
                CuciIconDef("trophy", "Juara", Icons.Outlined.EmojiEvents),
                CuciIconDef("gamepad", "Gamer", Icons.Outlined.SportsEsports),
                CuciIconDef("flame", "Aktif", Icons.Outlined.LocalFireDepartment)
            )
        )
    )

    val SV_ICONS = listOf(
        CuciSvIconItem("bag", "Tas/Belanja", Icons.Outlined.ShoppingBag),
        CuciSvIconItem("phone", "HP", Icons.Outlined.PhoneAndroid),
        CuciSvIconItem("laptop", "Laptop", Icons.Outlined.LaptopMac),
        CuciSvIconItem("headphone", "Headphone", Icons.Outlined.Headphones),
        CuciSvIconItem("watch", "Jam", Icons.Outlined.Watch),
        CuciSvIconItem("camera", "Kamera", Icons.Outlined.CameraAlt),
        CuciSvIconItem("shirt", "Pakaian", Icons.Outlined.Checkroom),
        CuciSvIconItem("shoe", "Sepatu", Icons.AutoMirrored.Outlined.DirectionsRun),
        CuciSvIconItem("book", "Buku", Icons.AutoMirrored.Outlined.MenuBook),
        CuciSvIconItem("gamepad", "Gaming", Icons.Outlined.SportsEsports),
        CuciSvIconItem("furniture", "Furnitur", Icons.Outlined.Weekend),
        CuciSvIconItem("food", "Makanan", Icons.Outlined.Restaurant),
        CuciSvIconItem("bike", "Sepeda", Icons.Outlined.DirectionsBike),
        CuciSvIconItem("tool", "Alat", Icons.Outlined.Construction),
        CuciSvIconItem("gift", "Hadiah", Icons.Outlined.CardGiftcard),
        CuciSvIconItem("beauty", "Perawatan", Icons.Outlined.AutoAwesome),
        CuciSvIconItem("sport", "Olahraga", Icons.Outlined.FitnessCenter),
        CuciSvIconItem("car", "Mobil", Icons.Outlined.DirectionsCar),
        CuciSvIconItem("music", "Musik", Icons.Outlined.MusicNote),
        CuciSvIconItem("health", "Kesehatan", Icons.Outlined.Medication),
        CuciSvIconItem("star", "Bintang", Icons.Outlined.StarBorder),
        CuciSvIconItem("other", "Lainnya", Icons.Outlined.Inventory2),
        CuciSvIconItem("tv", "TV/Monitor", Icons.Outlined.Tv),
        CuciSvIconItem("glasses", "Kacamata", Icons.Outlined.Visibility),
        CuciSvIconItem("ring", "Perhiasan", Icons.Outlined.FavoriteBorder),
        CuciSvIconItem("toy", "Koleksi", Icons.Outlined.EmojiEvents),
        CuciSvIconItem("plant", "Tanaman", Icons.Outlined.Eco),
        CuciSvIconItem("palette", "Seni", Icons.Outlined.Palette),
        CuciSvIconItem("pen", "Alat Tulis", Icons.Outlined.Edit)
    )

    private val ALL_ICONS_BY_KEY: Map<String, ImageVector> = buildMap {
        ACC_ICON_GROUPS.forEach { g -> g.icons.forEach { put(it.key, it.icon) } }
        CAT_ICON_GROUPS.forEach { g -> g.icons.forEach { put(it.key, it.icon) } }
        MEMBER_ICON_GROUPS.forEach { g -> g.icons.forEach { put(it.key, it.icon) } }
        SV_ICONS.forEach { put(it.key, it.icon) }
        ACCOUNT_TYPES.forEach { put(it.iconKey, it.icon) }
    }

    /**
     * Maps previously stored emoji strings (from existing SQLite rows or older JSON backups)
     * to curated Material Icon keys so existing user data renders seamlessly without DB migration.
     */
    private val LEGACY_EMOJI_TO_KEY: Map<String, String> = mapOf(
        // Account & Finance emojis
        "💵" to "payments", "💴" to "payments", "💶" to "payments", "💷" to "payments",
        "💰" to "wallet", "💸" to "payments", "🪙" to "dollar", "💳" to "credit_card",
        "🏧" to "bank", "🏦" to "bank", "💹" to "show_chart", "📈" to "trending_up",
        "📉" to "trending_down", "📊" to "bar_chart", "🤑" to "dollar", "💎" to "sparkles",
        "🏆" to "trophy", "🐷" to "savings", "👛" to "wallet", "👜" to "shopping_bag",
        "🎒" to "luggage", "🧳" to "luggage", "💼" to "work", "🗃️" to "folder",
        "🗂️" to "folder", "📦" to "inventory", "📁" to "folder", "🗄️" to "inventory",
        // Digital & Utilities
        "📱" to "smartphone", "📲" to "phone_android", "💻" to "laptop", "🖥️" to "tv",
        "📡" to "wifi", "📶" to "wifi", "🔌" to "power", "🔋" to "battery",
        "💾" to "inventory", "🌐" to "public", "⚡" to "bolt", "💡" to "lightbulb",
        "💧" to "water", "🌊" to "water", "🔥" to "flame", "🛒" to "shopping_cart",
        "🏪" to "store", "🏬" to "store",
        // Food & Drink
        "🍔" to "fastfood", "🍟" to "fastfood", "🌮" to "restaurant", "🌯" to "restaurant",
        "🍕" to "pizza", "🍣" to "restaurant", "🍱" to "restaurant", "🍜" to "restaurant",
        "🍝" to "restaurant", "🍛" to "restaurant", "🍲" to "restaurant", "🥩" to "restaurant",
        "🥗" to "restaurant", "🍗" to "restaurant", "🥚" to "restaurant", "🍞" to "bakery",
        "🥪" to "bakery", "🌭" to "fastfood", "🍿" to "fastfood", "🥟" to "restaurant",
        "🍦" to "icecream", "🍧" to "icecream", "🍨" to "icecream", "🍩" to "bakery",
        "🍪" to "bakery", "🎂" to "cake", "🍰" to "cake", "🧁" to "cake",
        "🍮" to "cake", "🍭" to "cake", "🍬" to "cake", "🍫" to "cake",
        "🍯" to "restaurant", "🥜" to "restaurant",
        "☕" to "coffee", "🍵" to "cafe", "🧉" to "cafe", "🧋" to "cafe",
        "🥤" to "bar", "🍺" to "bar", "🍷" to "bar", "🍹" to "bar",
        "🧊" to "bar", "🧃" to "bar",
        // Transport & Travel
        "🚗" to "car", "🚕" to "car", "🚙" to "car", "🏎️" to "car",
        "🛻" to "car", "🚌" to "bus", "🛵" to "motorcycle", "🏍️" to "motorcycle",
        "🚲" to "bike", "🛴" to "bike", "🚂" to "train", "🚢" to "boat",
        "✈️" to "flight", "⛽" to "gas", "🅿️" to "parking",
        "🌍" to "public", "🗺️" to "public", "🏖️" to "flight", "🏕️" to "luggage",
        "🏔️" to "luggage", "🏝️" to "flight", "📸" to "camera",
        // Shopping & Fashion
        "🛍️" to "shopping_bag", "👗" to "shirt", "👕" to "shirt", "👟" to "shoe",
        "💍" to "ring", "⌚" to "watch", "🕶️" to "glasses", "👓" to "glasses",
        "💄" to "sparkles",
        // Entertainment & Sports
        "🎮" to "gamepad", "🕹️" to "gamepad", "🎲" to "gamepad", "🎯" to "target",
        "🎳" to "gamepad", "🎭" to "movie", "🎬" to "movie", "📺" to "tv",
        "🎵" to "music", "🎸" to "music", "🎧" to "headphone", "🎨" to "palette",
        "🎟️" to "movie",
        "⚽" to "soccer", "🏀" to "basketball", "🎾" to "sport", "🏐" to "sport",
        "🎱" to "sport", "🏓" to "sport", "🏸" to "sport", "🥊" to "fitness",
        "🏋️" to "fitness", "🧘" to "fitness", "🏊" to "fitness", "🚴" to "bike",
        // Health & Education
        "💊" to "health", "🩺" to "medical", "🏥" to "hospital", "🩹" to "medical",
        "💉" to "medical", "🧬" to "psychology", "🧪" to "psychology", "💪" to "fitness",
        "🧴" to "sparkles", "🪥" to "health",
        "📚" to "school", "📖" to "book", "📝" to "pen", "✏️" to "pen",
        "🖊️" to "pen", "📓" to "notebook", "📐" to "school", "🔬" to "school",
        "🎓" to "school", "🏫" to "school",
        // Home & Misc
        "🏠" to "home", "🏡" to "home", "🏢" to "apartment", "🏣" to "apartment",
        "🏨" to "apartment", "🏭" to "apartment", "🏯" to "apartment", "🏰" to "apartment",
        "🏗️" to "tool", "🏘️" to "home", "🛋️" to "furniture", "🛁" to "home",
        "🚿" to "water", "🔨" to "tool", "🛠️" to "tool", "🔧" to "tool",
        "🧹" to "home", "🪴" to "plant",
        "🎉" to "gift", "🎊" to "gift", "🎈" to "gift", "🎁" to "gift",
        "🎀" to "gift", "❤️" to "heart", "💖" to "heart", "🙏" to "heart",
        "🕌" to "star", "🥳" to "gift",
        "🔑" to "key", "🔐" to "lock", "⚙️" to "settings", "📌" to "pin",
        "🗓️" to "calendar", "🔔" to "notifications", "🏷️" to "category", "🧾" to "receipt",
        // Member expressions / people / animals
        "😄" to "person", "😎" to "face", "🤩" to "star", "😇" to "smile",
        "🤗" to "smile", "😍" to "heart", "🤓" to "face", "😊" to "smile",
        "🥰" to "heart", "😆" to "smile", "😅" to "smile", "🤪" to "face",
        "🫡" to "face", "😌" to "smile",
        "👦" to "person", "👧" to "person", "🧑" to "person", "👨" to "person",
        "👩" to "person", "🧔" to "face", "👴" to "face", "👵" to "face",
        "👶" to "face", "👪" to "groups", "👫" to "group", "🤝" to "group",
        "🧑‍💼" to "work", "👩‍💼" to "work", "👨‍💼" to "business_center",
        "🧑‍🍳" to "restaurant", "🧑‍🎓" to "school", "🧑‍🏫" to "school",
        "🧑‍⚕️" to "medical", "🧑‍🔧" to "tool", "🧑‍💻" to "code", "🥷" to "shield",
        "🐶" to "pets", "🐱" to "pets", "🐰" to "pets", "🦊" to "pets",
        "🐻" to "pets", "🐼" to "pets", "🐯" to "pets", "🦁" to "pets",
        "🐸" to "pets", "🐧" to "pets",
        "🌟" to "star", "⭐" to "star", "💫" to "sparkles", "✨" to "sparkles",
        "🥇" to "trophy", "🎖️" to "trophy", "🏅" to "trophy", "🚀" to "flame"
    )

    fun normalizeIconKey(raw: String?, defaultKey: String): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return defaultKey
        if (ALL_ICONS_BY_KEY.containsKey(trimmed)) return trimmed
        return LEGACY_EMOJI_TO_KEY[trimmed] ?: defaultKey
    }

    fun normalizeCategoryIconKey(raw: String?): String = normalizeIconKey(raw, "pin")

    fun normalizeMemberIconKey(raw: String?): String = normalizeIconKey(raw, "person")

    fun normalizeAccountCustomIconKey(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (ALL_ICONS_BY_KEY.containsKey(trimmed)) return trimmed
        return LEGACY_EMOJI_TO_KEY[trimmed]
    }

    fun resolveIcon(raw: String?, fallback: ImageVector): ImageVector {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return fallback
        ALL_ICONS_BY_KEY[trimmed]?.let { return it }
        val mappedKey = LEGACY_EMOJI_TO_KEY[trimmed]
        if (mappedKey != null) {
            ALL_ICONS_BY_KEY[mappedKey]?.let { return it }
        }
        return fallback
    }

    fun resolveAccountIcon(acc: CuciAccountEntity?): ImageVector {
        if (acc == null) return Icons.Outlined.AccountBalanceWallet
        val custom = acc.icon?.trim().orEmpty()
        if (custom.isNotEmpty()) {
            return resolveIcon(custom, ACC_TYPE_ICON_MAP[acc.type] ?: Icons.Outlined.AccountBalanceWallet)
        }
        return ACC_TYPE_ICON_MAP[acc.type] ?: Icons.Outlined.AccountBalanceWallet
    }

    fun resolveAccountIcon(customIcon: String?, typeId: String): ImageVector {
        val custom = customIcon?.trim().orEmpty()
        val typeFallback = ACC_TYPE_ICON_MAP[typeId] ?: Icons.Outlined.AccountBalance
        if (custom.isNotEmpty()) {
            return resolveIcon(custom, typeFallback)
        }
        return typeFallback
    }

    fun resolveCategoryIcon(raw: String?): ImageVector =
        resolveIcon(raw, Icons.Outlined.PushPin)

    fun resolveMemberIcon(raw: String?): ImageVector =
        resolveIcon(raw, Icons.Outlined.Person)

    fun resolveWishlistIcon(key: String?): ImageVector =
        SV_ICONS.firstOrNull { it.key == key }?.icon
            ?: resolveIcon(key, Icons.Outlined.ShoppingBag)
}
