package com.kairo.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AssistantOverlayManifestSecurityTest {

    @Test
    fun `assist action uses exported wrapper while control overlay stays private`() {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        val document = factory.newDocumentBuilder().parse(sourceManifest())
        val activities = document.getElementsByTagName("activity")
        val activityElements = (0 until activities.length).map { activities.item(it) as Element }

        val wrapper = activityElements.single {
            it.androidAttribute("name") == ".LaunchOverlayActivity"
        }
        val overlay = activityElements.single {
            it.androidAttribute("name") == ".AssistantOverlayActivity"
        }

        assertEquals("true", wrapper.androidAttribute("exported"))
        assertTrue(wrapper.hasAction("android.intent.action.ASSIST"))
        assertEquals("false", overlay.androidAttribute("exported"))
        assertFalse(overlay.hasAction("android.intent.action.ASSIST"))
    }

    private fun sourceManifest(): File = sequenceOf(
        File("src/main/AndroidManifest.xml"),
        File("app/src/main/AndroidManifest.xml")
    ).firstOrNull(File::isFile)
        ?: error("Unable to locate app/src/main/AndroidManifest.xml")

    private fun Element.androidAttribute(name: String): String =
        getAttributeNS(ANDROID_NAMESPACE, name)

    private fun Element.hasAction(actionName: String): Boolean {
        val actions = getElementsByTagName("action")
        return (0 until actions.length).any {
            (actions.item(it) as Element).androidAttribute("name") == actionName
        }
    }

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    }
}
