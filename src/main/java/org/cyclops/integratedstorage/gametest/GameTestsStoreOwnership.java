package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.persist.StoreMeta;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.HashSet;
import java.util.Set;

/**
 * Tests the store ownership in {@link StoreManager}.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsStoreOwnership {

    public static final String TEMPLATE_EMPTY = "empty10";
    private static final BlockPos POS_A = new BlockPos(10, 64, 10);
    private static final BlockPos POS_B = new BlockPos(20, 64, 20);

    /**
     * A manager where block owners are active if they are explicitly marked as such,
     * as there are no store-holding blocks yet.
     */
    private static class TestManager extends StoreManager {
        private final Set<StoreOwner.Block> active = new HashSet<>();

        public TestManager(GameTestHelper helper) {
            super(helper.getLevel().getServer());
        }

        @Override
        protected boolean isActiveBlockOwner(int id, StoreOwner.Block owner) {
            return active.contains(owner);
        }
    }

    private static StoreOwner.Block owner(BlockPos pos) {
        return new StoreOwner.Block(Level.OVERWORLD, pos);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreateRegistersMeta(GameTestHelper helper) {
        StoreManager manager = new TestManager(helper);
        int id = manager.create(IngredientComponent.FLUIDSTACK, 16000);
        helper.assertValueEqual(manager.getMeta(id), new StoreMeta(IngredientComponent.FLUIDSTACK.getName(), 16000, StoreOwner.NONE), "meta");
        helper.assertTrue(manager.getRegistry().isDirty(), "registry dirty");
        helper.assertTrue(manager.getMeta(StoreManager.NO_STORE) == null, "no meta for unknown stores");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClaimReleaseCycle(GameTestHelper helper) {
        StoreManager manager = new TestManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);

        helper.assertValueEqual(manager.claimForBlock(id, Level.OVERWORLD, POS_A), id, "claim");
        helper.assertValueEqual(manager.getMeta(id).owner(), owner(POS_A), "owned by block A");
        helper.assertValueEqual(manager.claimForBlock(id, Level.OVERWORLD, POS_A), id, "claim again by the same block");

        manager.releaseToItem(id);
        helper.assertValueEqual(manager.getMeta(id).owner(), StoreOwner.ITEM, "owned by an item");
        helper.assertValueEqual(manager.claimForBlock(id, Level.NETHER, POS_B), id, "claim from an item");
        helper.assertValueEqual(manager.getMeta(id).owner(), new StoreOwner.Block(Level.NETHER, POS_B), "owned by block B");

        manager.release(id);
        helper.assertValueEqual(manager.getMeta(id).owner(), StoreOwner.NONE, "not owned");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClaimFromInactiveBlockMovesStore(GameTestHelper helper) {
        // The real check: there is no store-holding block at the previous owner's position
        StoreManager manager = new StoreManager(helper.getLevel().getServer());
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.claimForBlock(id, Level.OVERWORLD, helper.absolutePos(BlockPos.ZERO));
        helper.assertValueEqual(manager.claimForBlock(id, Level.OVERWORLD, POS_B), id, "same store");
        helper.assertValueEqual(manager.getMeta(id).owner(), owner(POS_B), "owned by block B");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testConflictingClaimCopies(GameTestHelper helper) {
        TestManager manager = new TestManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        IIngredientStore<ItemStack, Integer> store = manager.get(id, IngredientComponent.ITEMSTACK);
        store.insert(new ItemStack(Items.DIRT, 5), false);
        store.insert(new ItemStack(Items.STONE, 10), false);
        manager.claimForBlock(id, Level.OVERWORLD, POS_A);
        manager.active.add(owner(POS_A));

        int copyId = manager.claimForBlock(id, Level.OVERWORLD, POS_B);
        helper.assertTrue(copyId != StoreManager.NO_STORE && copyId != id, "a copy with a new id");
        helper.assertValueEqual(manager.getMeta(id).owner(), owner(POS_A), "original stays with block A");
        helper.assertValueEqual(manager.getMeta(copyId), new StoreMeta(IngredientComponent.ITEMSTACK.getName(), 1000, owner(POS_B)), "copy meta");

        IIngredientStore<ItemStack, Integer> copy = manager.get(copyId, IngredientComponent.ITEMSTACK);
        helper.assertTrue(copy != store, "separate store");
        helper.assertValueEqual(copy.getTypeCount(), 2, "copy type count");
        helper.assertTrue(ItemStack.matches(copy.getSlotPrototype(0), new ItemStack(Items.DIRT)), "dirt in slot 0");
        helper.assertValueEqual(copy.getSlotQuantity(0), 5L, "dirt count");
        helper.assertTrue(ItemStack.matches(copy.getSlotPrototype(1), new ItemStack(Items.STONE)), "stone in slot 1");
        helper.assertValueEqual(copy.getSlotQuantity(1), 10L, "stone count");

        copy.extract(new ItemStack(Items.STONE), ItemMatch.ITEM, 10, false);
        helper.assertValueEqual(store.getQuantity(new ItemStack(Items.STONE), ItemMatch.ITEM), 10L, "original unchanged");

        // The copy is saved on its own
        manager.unloadIfUnused(copyId);
        helper.assertValueEqual(manager.get(copyId, IngredientComponent.ITEMSTACK).getTypeCount(), 1, "copy after reload");

        // Claiming again from the same block keeps the copy
        helper.assertValueEqual(manager.claimForBlock(copyId, Level.OVERWORLD, POS_B), copyId, "claim copy again");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClaimUnknownStore(GameTestHelper helper) {
        helper.assertTrue(new TestManager(helper).claimForBlock(StoreManager.NO_STORE, Level.OVERWORLD, POS_A) == StoreManager.NO_STORE, "no store");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testClaimRecoversMissingMeta(GameTestHelper helper) {
        StoreManager manager = new TestManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1234);
        manager.getRegistry().remove(id);
        helper.assertValueEqual(manager.claimForBlock(id, Level.OVERWORLD, POS_A), id, "claim");
        helper.assertValueEqual(manager.getMeta(id), new StoreMeta(IngredientComponent.ITEMSTACK.getName(), 1234, owner(POS_A)), "recovered meta");
        helper.succeed();
    }

}
