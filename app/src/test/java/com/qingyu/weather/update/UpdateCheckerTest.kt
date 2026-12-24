package com.qingyu.weather.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private fun release(
        tag: String,
        draft: Boolean = false,
        prerelease: Boolean = false,
        apkName: String? = "qingyu-weather-$tag.apk"
    ): String {
        val assets = if (apkName == null) "[]" else """[{
            "name":"$apkName",
            "browser_download_url":"https://github.com/fuermos/qingyu-weather/releases/download/$tag/$apkName"
        }]"""
        return """{
          "tag_name":"$tag","draft":$draft,"prerelease":$prerelease,
          "html_url":"https://github.com/fuermos/qingyu-weather/releases/tag/$tag",
          "body":"notes $tag","assets":$assets
        }"""
    }

    @Test
    fun picksHighestSemverFromUnorderedReleases() {
        val body = "[${release("v1.10.12")},${release("v1.10.13")},${release("v1.10.11")}]"
        val info = UpdateChecker.parseReleases(body, "1.10.11")
        assertEquals("1.10.13", info?.version)
        assertTrue(info?.apkUrl?.endsWith("qingyu-weather-v1.10.13.apk") == true)
    }

    @Test
    fun ignoresDraftAndPrerelease() {
        val body = "[${release("v1.10.13")},${release("v1.10.14", draft = true)},${release("v1.10.15", prerelease = true)}]"
        assertEquals("1.10.13", UpdateChecker.parseReleases(body, "1.10.12")?.version)
    }

    @Test
    fun returnsNullWhenAlreadyLatest() {
        val body = "[${release("v1.10.13")},${release("v1.10.12")}]"
        assertNull(UpdateChecker.parseReleases(body, "1.10.13"))
    }

    @Test
    fun semanticVersionOrderHandlesMultiDigitSegments() {
        val body = "[${release("v1.10.9")},${release("v1.10.10")},${release("v1.10.2")}]"
        assertEquals("1.10.10", UpdateChecker.parseReleases(body, "1.10.2")?.version)
    }
}