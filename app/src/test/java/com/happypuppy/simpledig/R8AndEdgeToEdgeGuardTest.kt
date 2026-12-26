package com.happypuppy.simpledig

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class R8AndEdgeToEdgeGuardTest {
    private fun resolveAppDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "proguard-rules.pro").exists()) cwd else File(cwd, "app")
    }

    @Test
    fun proguardRulesAvoidBlanketLibgdxKeepWildcards() {
        val proguardRules = File(resolveAppDir(), "proguard-rules.pro").readText()
        val activeLines = proguardRules.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .joinToString("\n")

        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.backends.android.**",
            !activeLines.contains("com.badlogic.gdx.backends.android.**"),
        )
        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.graphics.**",
            !activeLines.contains("com.badlogic.gdx.graphics.**"),
        )
        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.utils.**",
            !activeLines.contains("com.badlogic.gdx.utils.**"),
        )
        assertTrue(
            "proguard-rules.pro must not suppress all libGDX warnings with -dontwarn com.badlogic.gdx.**",
            !activeLines.contains("-dontwarn com.badlogic.gdx.**"),
        )
        assertTrue(
            "proguard-rules.pro must preserve JNI native methods and descriptors",
            activeLines.contains("-keepclasseswithmembernames,includedescriptorclasses") &&
                activeLines.contains("native <methods>;"),
        )
    }

    @Test
    fun api35StylesOmitDeprecatedBarColorsAndUseAlwaysCutout() {
        val stylesV35File = File(resolveAppDir(), "src/main/res/values-v35/styles.xml")
        assertTrue("values-v35/styles.xml must exist", stylesV35File.exists())
        val stylesV35Xml = stylesV35File.readText()

        assertTrue(
            "values-v35/styles.xml must override SimpleDigTheme.Base",
            stylesV35Xml.contains("SimpleDigTheme.Base"),
        )
        assertTrue(
            "values-v35/styles.xml must set windowBackground",
            stylesV35Xml.contains("android:windowBackground"),
        )
        assertTrue(
            "values-v35/styles.xml must set always cutout mode",
            stylesV35Xml.contains("always"),
        )
        assertTrue(
            "values-v35/styles.xml must omit deprecated statusBarColor",
            !stylesV35Xml.contains("android:statusBarColor"),
        )
        assertTrue(
            "values-v35/styles.xml must omit deprecated navigationBarColor",
            !stylesV35Xml.contains("android:navigationBarColor"),
        )
    }

    @Test
    fun androidManifestDeclaresGameCategoryAndSmallestScreenSize() {
        val manifestXml = File(resolveAppDir(), "src/main/AndroidManifest.xml").readText()
        assertTrue(
            "AndroidManifest.xml must declare android:appCategory=\"game\" for Android 16 large screens",
            manifestXml.contains("android:appCategory=\"game\""),
        )
        val configChangesMatch = Regex("""android:configChanges="([^"]+)"""").find(manifestXml)
        assertTrue("AndroidManifest.xml must declare android:configChanges", configChangesMatch != null)
        val flags = configChangesMatch!!.groupValues[1].split("|").map { it.trim() }
        assertTrue(
            "android:configChanges must include smallestScreenSize (found: $flags)",
            "smallestScreenSize" in flags,
        )
    }

    @Test
    fun dirtMaskRendererUsesManagedPixmapTextureData() {
        val src = File(
            resolveAppDir(),
            "src/main/java/com/happypuppy/simpledig/render/DirtMaskRenderer.kt",
        ).readText()
        assertTrue(
            "DirtMaskRenderer must use PixmapTextureData with managed = true for EGL context loss recovery",
            src.contains("PixmapTextureData(maskPixmap, null, false, false, true)"),
        )
        assertTrue(
            "DirtMaskRenderer must not construct an unmanaged Texture(maskPixmap)",
            !src.contains("Texture(maskPixmap)"),
        )
        assertTrue(
            "DirtMaskRenderer must upload dirty cells via texture.load(textureData) instead of texture.draw(maskPixmap)",
            src.contains("texture.load(textureData)") && !src.contains("texture.draw(maskPixmap"),
        )
    }
}
