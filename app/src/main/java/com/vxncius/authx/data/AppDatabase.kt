package com.vxncius.authx.data
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
@Database(entities = [VaultItem::class, Passkey::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao
    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE?.let { return it }
                System.loadLibrary("sqlcipher")
                // Both bindings use the SQLCipher 4 file format. Preserve the existing database key.
                val factory = SupportOpenHelperFactory("default_passphrase_for_demo".toByteArray())
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "vxvault_auth_db"
                ).openHelperFactory(factory)
                    .addMigrations(object : androidx.room.migration.Migration(3, 4) {
                        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                            db.execSQL("""CREATE TABLE passkeys (
                                credentialId TEXT NOT NULL PRIMARY KEY, rpId TEXT NOT NULL,
                                userHandle TEXT NOT NULL, username TEXT NOT NULL,
                                wrappedKey BLOB NOT NULL, backedUp INTEGER NOT NULL)""")
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

