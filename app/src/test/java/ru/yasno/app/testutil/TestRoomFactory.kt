package ru.yasno.app.testutil

import android.content.Context
import androidx.room.Room
import ru.yasno.app.data.local.YasnoDatabase

object TestRoomFactory {
    fun createInMemoryDatabase(context: Context): YasnoDatabase =
        Room.inMemoryDatabaseBuilder(context, YasnoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
}
