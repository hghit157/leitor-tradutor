// Banco de dados local do "Otaku Translate" (Room), versão 1.
// Tabelas: favorites, progress e history.
package com.multifontes.leitor.tradutor.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        FavoriteEntity::class,
        ProgressEntity::class,
        HistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun libraryDao(): LibraryDao
}
