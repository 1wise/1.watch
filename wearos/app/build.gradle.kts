// =============================================================================
// Timestamp: 2026-12-09
// Version: 1.3.4
// Author & Credits: https://www.alawise.es/1-s
// Zero-dex release-signed Wear OS Watch Face Format v2 build (minSdk >= 33).
// =============================================================================
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    id("com.android.application")
}

// Keep pure-XML Watch Face Format package free of Kotlin stdlib bloat
configurations.all {
    exclude(group = "org.jetbrains.kotlin")
}

android {
    namespace = "es.panipsys.watchface"
    compileSdk = 36

    defaultConfig {
        applicationId = "es.panipsys.watchface"
        minSdk = 33
        targetSdk = 36
        versionCode = 27
        versionName = "1.7.2"
    }

    signingConfigs {
        create("release") {
            val sys_key = System.getenv("PAN_KEYSTORE")
            if (!sys_key.isNullOrBlank() && file(sys_key).exists()) {
                storeFile = file(sys_key)
                storePassword = System.getenv("PAN_STOREPASS") ?: ""
                keyAlias = System.getenv("PAN_KEYALIAS") ?: "panipsys_rel"
                keyPassword = System.getenv("PAN_KEYPASS") ?: ""
            }
        }
    }

    buildTypes {
        release {
            val cfg_rel = signingConfigs.getByName("release")
            if (cfg_rel.storeFile != null) {
                signingConfig = cfg_rel
            }
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
}

// Strip dex/classes.dex inside base.zip before BundleToolWorkAction validates the AAB
tasks.matching { it.name == "packageReleaseBundle" }.configureEach {
    mustRunAfter("packageRelease")
    doFirst {
        inputs.files.files.flatMap { rad_f ->
            if (rad_f.isDirectory) rad_f.walkTopDown().toList() else listOf(rad_f)
        }.filter { arc_f ->
            arc_f.isFile && (arc_f.extension == "zip" || arc_f.extension == "aab")
        }.forEach { arc_zip ->
            val hst_dex = ZipFile(arc_zip).use { zf ->
                zf.entries().asSequence().any { it.name.endsWith(".dex") }
            }
            if (hst_dex) {
                val arc_tmp = File(arc_zip.parentFile, "${arc_zip.name}.nodex")
                ZipFile(arc_zip).use { zip_in ->
                    ZipOutputStream(arc_tmp.outputStream().buffered()).use { zip_out ->
                        val enm_ent = zip_in.entries()
                        while (enm_ent.hasMoreElements()) {
                            val ent_act = enm_ent.nextElement()
                            if (!ent_act.name.endsWith(".dex")) {
                                val ent_nva = ZipEntry(ent_act.name).apply {
                                    time = ent_act.time
                                }
                                zip_out.putNextEntry(ent_nva)
                                zip_in.getInputStream(ent_act).use { flj_in -> flj_in.copyTo(zip_out) }
                                zip_out.closeEntry()
                            }
                        }
                    }
                }
                arc_zip.delete()
                arc_tmp.renameTo(arc_zip)
            }
        }
    }
}
