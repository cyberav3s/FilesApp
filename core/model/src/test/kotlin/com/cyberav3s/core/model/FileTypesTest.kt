package com.cyberav3s.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FileTypesTest {
    @Test fun classifiesByExtensionCaseInsensitively() {
        assertEquals(FileKind.Apk, FileTypes.kindOf("recompa.APK", isDirectory = false))
        assertEquals(FileKind.Archive, FileTypes.kindOf("Romans.2017.zip", isDirectory = false))
        assertEquals(FileKind.Audio, FileTypes.kindOf("For The Sake of Love.mp3", isDirectory = false))
        assertEquals(FileKind.Code, FileTypes.kindOf("Main.kt", isDirectory = false))
    }

    @Test fun directoriesAreFoldersRegardlessOfName() {
        assertEquals(FileKind.Folder, FileTypes.kindOf("photos.zip", isDirectory = true))
    }

    @Test fun unknownOrMissingExtensionIsOther() {
        assertEquals(FileKind.Other, FileTypes.kindOf("README", isDirectory = false))
        assertEquals(FileKind.Other, FileTypes.kindOf("data.xyz", isDirectory = false))
    }
}
