package com.codeoxy.kicktv.data.storage

import java.io.File

/**
 * Bozuk ayar dosyasını yenisiyle değiştirmeden önce bir kenara kopyalar;
 * favoriler sonradan elle kurtarılabilsin. Önceki yedeklerin üstüne yazmaz.
 * Kopyalanamazsa hata yukarı çıkar ve asıl dosyaya dokunulmaz.
 */
fun backupCorruptStore(source: File, targetDir: File, timestamp: Long): File =
    source.copyTo(File(targetDir, "${source.name}.corrupt-$timestamp"))
