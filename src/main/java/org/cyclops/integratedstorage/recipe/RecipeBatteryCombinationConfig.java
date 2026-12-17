package org.cyclops.integratedstorage.recipe;

import org.cyclops.cyclopscore.config.extendedconfig.RecipeConfig;
import org.cyclops.integratedstorage.IntegratedStorage;

/**
 * Config for {@link RecipeBatteryCombination}.
 * @author rubensworks
 */
public class RecipeBatteryCombinationConfig extends RecipeConfig<RecipeBatteryCombination> {

    public RecipeBatteryCombinationConfig() {
        super(IntegratedStorage._instance,
                "crafting_special_battery_combination",
                eConfig -> new RecipeSerializerBatteryCombination());
    }

}
