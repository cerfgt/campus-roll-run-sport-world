package com.campus.rollrun.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

public final class AiSportLayoutContractTest {
    @Test public void screenExposesSportModeTargetAndDistinctFinishControls() throws Exception {
        Path layout = Path.of("src/main/res/layout/fragment_jump_rope.xml");
        Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(Files.newInputStream(layout));
        assertEquals("Spinner", findById(document, "sportSelector").getTagName());
        assertEquals("Spinner", findById(document, "modeSelector").getTagName());
        Element target = findById(document, "targetCount");
        assertEquals("EditText", target.getTagName());
        assertEquals("number", target.getAttribute("android:inputType"));
        assertEquals("@string/target_count", target.getAttribute("android:hint"));
        Element skip = findById(document, "skip");
        assertEquals("@string/skip_and_upload", skip.getAttribute("android:text"));
        assertEquals("@string/end_ai", findById(document, "end").getAttribute("android:text"));
    }

    private static Element findById(Document document, String id) {
        NodeList nodes = document.getElementsByTagName("*");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element element = (Element) nodes.item(i);
            if (element.getAttribute("android:id").equals("@+id/" + id)) return element;
        }
        assertNotNull("missing view id " + id, null);
        return null;
    }
}
