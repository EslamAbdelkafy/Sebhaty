package com.tasbeeh.app.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DhikrEntity::class, SessionEntity::class, DailyStatEntity::class],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun dhikrDao(): DhikrDao
    abstract fun sessionDao(): SessionDao
    abstract fun dailyStatDao(): DailyStatDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context,
                AppDatabase::class.java,
                "sebhaty.db"
            )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        populateDefaultAdhkar(db)
                    }
                })
                .build()
        }

        private fun populateDefaultAdhkar(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            db.beginTransaction()
            try {
                DefaultAdhkarSeed.items.forEachIndexed { index, seed ->
                    val values = ContentValues().apply {
                        put("text", seed.first)
                        put("targetCount", seed.second)
                        put("currentCount", 0)
                        put("totalCount", 0L)
                        put("sortOrder", index)
                        put("isDefault", 1)
                        put("createdAt", now + index)
                    }
                    db.insert("adhkar", SQLiteDatabase.CONFLICT_REPLACE, values)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}

object DefaultAdhkarSeed {
    val items: List<Pair<String, Int>> = listOf(
        "سُبْحَانَ اللَّهِ" to 33,
        "الْحَمْدُ لِلَّهِ" to 33,
        "اللَّهُ أَكْبَرُ" to 34,
        "لَا إِلَهَ إِلَّا اللَّهُ" to 100,
        "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ" to 100,
        "سُبْحَانَ اللَّهِ الْعَظِيمِ" to 33,
        "أَسْتَغْفِرُ اللَّهَ الْعَظِيمَ وَأَتُوبُ إِلَيْهِ" to 100,
        "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ" to 33,
        "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ" to 100,
        "سُبْحَانَ اللَّهِ، وَالْحَمْدُ لِلَّهِ، وَلَا إِلَهَ إِلَّا اللَّهُ، وَاللَّهُ أَكْبَرُ" to 33,
        "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ" to 100,
        "لَا إِلَهَ إِلَّا أَنْتَ سُبْحَانَكَ إِنِّي كُنْتُ مِنَ الظَّالِمِينَ" to 33,
        "حَسْبُنَا اللَّهُ وَنِعْمَ الْوَكِيلُ" to 33,
        "رَبِّ اغْفِرْ لِي وَلِوَالِدَيَّ وَلِلْمُؤْمِنِينَ" to 33,
        "اللَّهُمَّ إِنَّكَ عَفُوٌّ تُحِبُّ الْعَفْوَ فَاعْفُ عَنِّي" to 33,
        "يَا حَيُّ يَا قَيُّومُ بِرَحْمَتِكَ أَسْتَغِيثُ" to 33,
        "رَضِيتُ بِاللَّهِ رَبًّا، وَبِالْإِسْلَامِ دِينًا، وَبِمُحَمَّدٍ ﷺ نَبِيًّا" to 3,
        "بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ" to 3
    )
}
