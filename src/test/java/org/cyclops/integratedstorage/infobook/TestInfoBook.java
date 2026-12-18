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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * Checks that the info book sections only refer to things that exist.
 * @author rubensworks
 */
public class TestInfoBook {

    private static final String ADVANCEMENTS = "/data/integratedstorage/advancement/";

    private static final List<Document> books = new ArrayList<>();
    private static JsonObject lang;

    @BeforeClass
    public static void load() throws Exception {
        for (String path : List.of("/data/integratedstorage/info/storage_info.xml", "/data/integratedstorage/info/storage_tutorials.xml")) {
            try (InputStream stream = resource(path)) {
                books.add(DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stream));
            }
        }
        lang = json("/assets/integratedstorage/lang/en_us.json");
    }

    private static InputStream resource(String path) {
        InputStream stream = TestInfoBook.class.getResourceAsStream(path);
        assertThat(path, stream, notNullValue());
        return stream;
    }

    private static JsonObject json(String path) throws Exception {
        try (InputStream stream = resource(path)) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static String dataPath(String id, String folder) {
        String[] parts = id.split(":");
        return "/data/" + parts[0] + "/" + folder + "/" + parts[1] + ".json";
    }

    private static List<Element> elements(String tag) {
        List<Element> elements = new ArrayList<>();
        for (Document book : books) {
            NodeList nodes = book.getElementsByTagName(tag);
            for (int i = 0; i < nodes.getLength(); i++) {
                elements.add((Element) nodes.item(i));
            }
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

    private static Set<String> tutorialAdvancements() {
        return elements("advancement").stream().map(e -> e.getAttribute("id")).collect(Collectors.toSet());
    }

    private static Set<String> ownAdvancements() throws Exception {
        Path root = Paths.get(TestInfoBook.class.getResource(ADVANCEMENTS).toURI());
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile)
                    .map(file -> "integratedstorage:" + root.relativize(file).toString().replace('\\', '/').replace(".json", ""))
                    .collect(Collectors.toSet());
        }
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
    public void testRecipesExist() {
        for (Element appendix : elements("appendix")) {
            if (appendix.getAttribute("type").equals("minecraft:crafting")) {
                String id = appendix.getTextContent().trim();
                assertThat("Unknown recipe " + id, TestInfoBook.class.getResource(dataPath(id, "recipe")), notNullValue());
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

    @Test
    public void testTutorialAdvancementsExist() {
        for (String id : tutorialAdvancements()) {
            assertThat("Unknown advancement " + id, TestInfoBook.class.getResource(dataPath(id, "advancement")), notNullValue());
        }
    }

    @Test
    public void testAdvancementsInTutorials() throws Exception {
        Set<String> inTutorials = tutorialAdvancements();
        for (String id : ownAdvancements()) {
            if (!id.equals("integratedstorage:root")) {
                assertThat("Advancement in no tutorial " + id, inTutorials.contains(id), is(true));
            }
        }
    }

    @Test
    public void testAdvancementsAreValid() throws Exception {
        for (String id : ownAdvancements()) {
            JsonObject advancement = json(dataPath(id, "advancement"));
            JsonObject display = advancement.getAsJsonObject("display");
            for (String field : List.of("title", "description")) {
                String key = display.getAsJsonObject(field).get("translate").getAsString();
                assertThat("Missing lang key " + key + " of " + id, lang.has(key), is(true));
            }
            String parent = advancement.get("parent").getAsString();
            assertThat("Unknown parent " + parent + " of " + id, TestInfoBook.class.getResource(dataPath(parent, "advancement")), notNullValue());
        }
    }

}
