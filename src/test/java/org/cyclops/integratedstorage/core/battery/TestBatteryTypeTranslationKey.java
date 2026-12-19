package org.cyclops.integratedstorage.core.battery;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.TestIngredients;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Set;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestBatteryTypeTranslationKey {

    private Language previous;
    private IBatteryType<TestIngredients.TestStack, Integer> type;

    @Before
    public void beforeEach() {
        previous = Language.getInstance();
        Language.inject(new KeysLanguage(Set.of("gui.integratedstorage.battery.types.mod.thing")));
        type = new TestBatteryType(ResourceLocation.parse("mod:thing"), TestIngredients.COMPONENT, 10);
    }

    @After
    public void afterEach() {
        Language.inject(previous);
    }

    @Test
    public void testTranslatedForType() {
        assertThat(type.getTranslationKey("gui.integratedstorage.battery.types"), is("gui.integratedstorage.battery.types.mod.thing"));
    }

    @Test
    public void testFallbackToBaseKey() {
        assertThat(type.getTranslationKey("tooltip.integratedstorage.battery.locked"), is("tooltip.integratedstorage.battery.locked"));
    }

    private static class KeysLanguage extends Language {

        private final Set<String> keys;

        private KeysLanguage(Set<String> keys) {
            this.keys = keys;
        }

        @Override
        public String getOrDefault(String key, String defaultValue) {
            return keys.contains(key) ? key : defaultValue;
        }

        @Override
        public boolean has(String key) {
            return keys.contains(key);
        }

        @Override
        public boolean isDefaultRightToLeft() {
            return false;
        }

        @Override
        public FormattedCharSequence getVisualOrder(FormattedText text) {
            return FormattedCharSequence.EMPTY;
        }
    }

}
