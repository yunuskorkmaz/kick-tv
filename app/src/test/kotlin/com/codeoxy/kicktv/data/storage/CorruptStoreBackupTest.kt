package com.codeoxy.kicktv.data.storage

import org.junit.Assert.assertArrayEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CorruptStoreBackupTest {

    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `yedek asil dosyanin baytlarini korur`() {
        val bytes = byteArrayOf(10, 0, 0, 42)
        val source = folder.newFile("settings.preferences_pb").apply { writeBytes(bytes) }

        val backup = backupCorruptStore(source, folder.newFolder("backup"), timestamp = 1L)

        assertArrayEquals(bytes, backup.readBytes())
        assertArrayEquals(bytes, source.readBytes())
    }
}
