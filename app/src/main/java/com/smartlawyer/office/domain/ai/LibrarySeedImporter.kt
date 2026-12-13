package com.smartlawyer.office.domain.ai

import android.content.Context
import com.smartlawyer.office.data.local.LibraryDao

class LibrarySeedImporter(
    private val context: Context,
    private val libraryDao: LibraryDao,
    private val ragEngine: LocalLegalRagEngine
) {
    suspend fun importInitialLawsIfNeeded(): Int = 0
}
