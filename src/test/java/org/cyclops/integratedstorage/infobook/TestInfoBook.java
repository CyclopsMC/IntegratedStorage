package org.cyclops.integratedstorage.infobook;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.BeforeClass;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * Checks that the info book section only refers to things that exist.
 * @author rubensworks
 */
public class TestInfoBook {

    private static Document book;
    private static JsonObject lang;

    @BeforeClass
    public static void load() throws Exception {
        try (InputStream stream = resource("/data/integratedstorage/info/storage_info.xml")) {
            book = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stream);
        }
        try (InputStream stream = resource("/assets/integratedstorage/lang/en_us.json")) {
            lang = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static InputStream resource(String path) {
        InputStream stream = TestInfoBook.class.getResourceAsStream(path);
        assertThat(path, stream, notNullValue());
        return stream;
    }

    private static List<Element> elements(String tag) {
        NodeList nodes = book.getElementsByTagName(tag);
        List<Element> elements = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            elements.add((Element) nodes.item(i));
        }
        return elements;
    }

    private static Set<String> usedKeys() {
        Set<String> keys = new HashSet<>();
        for (Element section : elements("section")) {
            keys.add(section.getAttribute("name"));
        }
        for (Element paragraph : elements("paragraph")) {
            keys.add(paragraph.getTextContent().trim());
        }
        return keys;
    }

    @Test
    public void testLangKeysExist() {
        for (String key : usedKeys()) {
            assertThat("Missing lang key " + key, lang.has(key), is(true));
        }
    }

    @Test
    public void testNoUnusedLangKeys() {
        Set<String> used = usedKeys();
        for (String key : lang.keySet()) {
            if (key.startsWith("info_book.integratedstorage.")) {
                assertThat("Unused lang key " + key, used.contains(key), is(true));
            }
        }
    }

    @Test
    public void testRecipesExist() throws Exception {
        for (Element appendix : elements("appendix")) {
            if (appendix.getAttribute("type").equals("minecraft:crafting")) {
                String[] id = appendix.getTextContent().trim().split(":");
                assertThat(id[0], is("integratedstorage"));
                resource("/data/integratedstorage/recipe/" + id[1] + ".json").close();
            }
        }
    }

    @Test
    public void testAspectsExist() {
        for (Element appendix : elements("appendix")) {
            if (appendix.getAttribute("type").equals("integrateddynamics:aspect")) {
                String[] id = appendix.getTextContent().trim().split(":");
                assertThat(id[0], is("integratedstorage"));
                String key = "aspect.integratedstorage." + id[1].replace('_', '.');
                assertThat("Unknown aspect " + id[1], lang.has(key), is(true));
            }
        }
    }

    @Test
    public void testTagsAreBlocks() {
        for (Element tag : elements("tag")) {
            String[] id = tag.getTextContent().trim().split(":");
            assertThat(id[0], is("integratedstorage"));
            assertThat("Unknown block " + id[1], lang.has("block.integratedstorage." + id[1]), is(true));
        }
    }

}
