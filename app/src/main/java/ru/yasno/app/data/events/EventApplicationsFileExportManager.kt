package ru.yasno.app.data.events

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EventApplicationsFileExportManager
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        fun openOutputStream(uri: Uri): OutputStream =
            context.contentResolver.openOutputStream(uri)
                ?: throw IOException("Cannot open export destination")
    }
