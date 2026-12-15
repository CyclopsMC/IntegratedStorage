package org.cyclops.integratedstorage;

import org.cyclops.cyclopscore.helper.MinecraftHelpers;

/**
 * Class that can hold basic static things that are better not hard-coded
 * like mod details, texture paths, ID's...
 * @author rubensworks (aka kroeserr)
 *
 */
@SuppressWarnings("javadoc")
public class Reference {

    // Mod info
    public static final String MOD_ID = "integratedstorage";
    public static final String VERSION_URL = "https://raw.githubusercontent.com/CyclopsMC/Versions/master/" + MinecraftHelpers.getMinecraftVersionMajorMinor() + "/IntegratedStorage.txt";

    // MOD ID's
    public static final String MOD_CYCLOPSCORE = "cyclopscore";
    public static final String MOD_COMMONCAPABILITIES = "commoncapabilities";
    public static final String MOD_INTEGRATEDDYNAMICS = "integrateddynamics";

}
