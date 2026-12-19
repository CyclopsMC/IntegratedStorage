package org.cyclops.integratedstorage.gametest;

import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.persist.StoreMeta;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.persist.StoreRegistry;
import org.cyclops.integratedstorage.core.persist.StoreSavedData;
import org.cyclops.integratedstorage.core.persist.StoreSerializer;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Tests {@link StoreManager} with the overworld's data storage.
 * Tests use their own manager, so that unloading does not affect stores of other tests.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsStoreManager {

    public static final String TEMPLATE_EMPTY = "empty10";

    private static StoreManager newManager(GameTestHelper helper) {
        return new StoreManager(helper.getLevel().getServer());
    }

    private static DimensionDataStorage getStorage(GameTestHelper helper) {
        return helper.getLevel().getServer().overworld().getDataStorage();
    }

    private static Path getStoreFolder(GameTestHelper helper) {
        return getStorage(helper).getDataFile(StoreManager.FOLDER + "/x").toPath().getParent();
    }

    private static File getStoreFile(GameTestHelper helper, int id) {
        return getStorage(helper).getDataFile(StoreManager.getName(id));
    }

    private static ItemStack named(String name, int count) {
        ItemStack stack = new ItemStack(Items.STONE, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testGlobalInstanceExists(GameTestHelper helper) {
        helper.assertTrue(StoreManager.getInstance().getServer() == helper.getLevel().getServer(), "manager of this server");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreateAndGet(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        IIngredientStore<ItemStack, Integer> store = manager.get(id, IngredientComponent.ITEMSTACK);
        helper.assertTrue(store != null, "store exists");
        helper.assertTrue(manager.get(id) == store, "same store instance");
        helper.assertValueEqual(store.getCapacity(), 1000L, "capacity");
        helper.assertTrue(manager.get(id, IngredientComponent.FLUIDSTACK) == null, "no store of another component");
        helper.assertTrue(manager.get(StoreManager.NO_STORE) == null, "no unknown store");
        helper.assertTrue(manager.create(IngredientComponent.ITEMSTACK, 1000) != id, "fresh ids");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testIdsComeFromGlobalCounter(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int before = IntegratedStorage.globalCounters.getNext(StoreManager.GLOBALCOUNTER_KEY);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        helper.assertTrue(id > before, "id after the previous counter value");
        helper.assertTrue(IntegratedStorage.globalCounters.getNext(StoreManager.GLOBALCOUNTER_KEY) > id, "counter advanced");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreateSkipsUsedIds(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int registered = IntegratedStorage.globalCounters.getNext(StoreManager.GLOBALCOUNTER_KEY);
        manager.getRegistry().put(registered, new StoreMeta(IngredientComponent.ITEMSTACK.getName(), 1000, StoreOwner.NONE));
        int cached = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.getRegistry().remove(cached);
        int saved = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.getRegistry().remove(saved);
        manager.unloadIfUnused(saved);
        IOUtilities.waitUntilIOWorkerComplete();
        int free = IntegratedStorage.globalCounters.getNext(StoreManager.GLOBALCOUNTER_KEY);

        // Simulate a counter that fell behind, such as after a crash
        IntIterator counter = IntList.of(registered, cached, saved, free).iterator();
        StoreManager behind = new StoreManager(helper.getLevel().getServer()) {
            @Override
            protected int nextCounterValue() {
                return counter.nextInt();
            }
        };
        helper.assertValueEqual(behind.create(IngredientComponent.ITEMSTACK, 1000), free, "used ids are skipped");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreatedIdsSurviveCrash(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        IOUtilities.waitUntilIOWorkerComplete();
        helper.assertTrue(getStoreFile(helper, id).exists(), "file written on creation");

        // Simulate a crash before the next full save, which loses the registry entry, the cached store and the counter value
        manager.getRegistry().remove(id);
        getStorage(helper).cache.remove(StoreManager.getName(id));
        int free = IntegratedStorage.globalCounters.getNext(StoreManager.GLOBALCOUNTER_KEY);
        IntIterator counter = IntList.of(id, free).iterator();
        StoreManager restarted = new StoreManager(helper.getLevel().getServer()) {
            @Override
            protected int nextCounterValue() {
                return counter.nextInt();
            }
        };
        helper.assertValueEqual(restarted.create(IngredientComponent.ITEMSTACK, 1000), free, "id of the lost store is not reused");

        // A battery in a chunk that was saved before the crash still gets its own store
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        helper.assertValueEqual(restarted.claimForBlock(id, helper.getLevel().dimension(), pos), id, "block keeps its store");
        helper.assertTrue(restarted.get(id, IngredientComponent.ITEMSTACK) != null, "store loaded from its file");
        helper.assertValueEqual(restarted.getMeta(id).owner(), new StoreOwner.Block(helper.getLevel().dimension(), pos), "store registered again");
        restarted.delete(id);
        restarted.delete(free);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSaveAndReload(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        IIngredientStore<ItemStack, Integer> store = manager.get(id, IngredientComponent.ITEMSTACK);
        store.insert(new ItemStack(Items.DIRT, 30), false);
        store.insert(named("a", 20), false);
        store.insert(new ItemStack(Items.STONE, 10), false);
        store.extract(new ItemStack(Items.DIRT), ItemMatch.ITEM, 30, false);

        helper.assertTrue(manager.unloadIfUnused(id), "unloaded");
        helper.assertTrue(!manager.isLoaded(id), "not loaded");
        IOUtilities.waitUntilIOWorkerComplete();
        helper.assertTrue(getStorage(helper).getDataFile(StoreManager.getName(id)).exists(), "file exists");

        IIngredientStore<ItemStack, Integer> reloaded = manager.get(id, IngredientComponent.ITEMSTACK);
        helper.assertTrue(reloaded != null && reloaded != store, "reloaded as a new instance");
        helper.assertValueEqual(reloaded.getTypeCount(), 2, "type count");
        helper.assertTrue(ItemStack.matches(reloaded.getSlotPrototype(0), new ItemStack(Items.STONE)), "stone in slot 0");
        helper.assertValueEqual(reloaded.getSlotQuantity(0), 10L, "stone count");
        helper.assertTrue(ItemStack.matches(reloaded.getSlotPrototype(1), named("a", 1)), "named stone in slot 1");
        helper.assertValueEqual(reloaded.getSlotQuantity(1), 20L, "named stone count");
        helper.assertValueEqual(reloaded.getUsed(), 30L, "used");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidStoreSaveAndReload(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int id = manager.create(IngredientComponent.FLUIDSTACK, 64000);
        manager.get(id, IngredientComponent.FLUIDSTACK).insert(new FluidStack(Fluids.LAVA, 12345), false);
        manager.unloadIfUnused(id);
        IIngredientStore<FluidStack, Integer> reloaded = manager.get(id, IngredientComponent.FLUIDSTACK);
        helper.assertTrue(FluidStack.matches(reloaded.getSlotPrototype(0), new FluidStack(Fluids.LAVA, 1)), "lava");
        helper.assertValueEqual(reloaded.getSlotQuantity(0), 12345L, "amount");
        helper.assertValueEqual(reloaded.getCapacity(), 64000L, "capacity");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testDirtyTracking(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        StoreSavedData data = getStorage(helper).get(StoreSavedData.FACTORY, StoreManager.getName(id));
        helper.assertTrue(data != null && !data.isDirty(), "new stores are saved right away");

        IIngredientStore<ItemStack, Integer> store = manager.get(id, IngredientComponent.ITEMSTACK);
        store.insert(new ItemStack(Items.STONE, 10), true);
        store.extract(new ItemStack(Items.STONE), ItemMatch.ITEM, 10, false);
        helper.assertTrue(!data.isDirty(), "not dirty without changes");
        store.insert(new ItemStack(Items.STONE, 10), false);
        helper.assertTrue(data.isDirty(), "dirty after insertion");

        manager.unloadIfUnused(id);
        manager.get(id);
        StoreSavedData reloaded = getStorage(helper).get(StoreSavedData.FACTORY, StoreManager.getName(id));
        helper.assertTrue(reloaded != null && reloaded != data && !reloaded.isDirty(), "not dirty after loading");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testReferencesPreventUnloading(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.addReference(id);
        manager.addReference(id);
        helper.assertValueEqual(manager.getReferences(id), 2, "references");
        helper.assertTrue(!manager.unloadIfUnused(id), "not unloaded with two references");
        manager.removeReference(id);
        helper.assertTrue(!manager.unloadIfUnused(id), "not unloaded with one reference");
        manager.removeReference(id);
        helper.assertValueEqual(manager.getReferences(id), 0, "no references");
        helper.assertTrue(manager.unloadIfUnused(id), "unloaded without references");
        helper.assertTrue(!manager.unloadIfUnused(id), "not unloaded twice");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testUnloadUnused(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int used = manager.create(IngredientComponent.ITEMSTACK, 1000);
        int unused = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.addReference(used);

        helper.assertValueEqual(manager.unloadUnused(Integer.MAX_VALUE), 0, "nothing unloaded before the delay");
        helper.assertValueEqual(manager.unloadUnused(0), 1, "unused store unloaded");
        helper.assertTrue(manager.isLoaded(used), "used store stays loaded");
        helper.assertTrue(!manager.isLoaded(unused), "unused store is unloaded");

        // Loading again makes a store eligible again
        manager.get(unused);
        manager.removeReference(used);
        helper.assertValueEqual(manager.unloadUnused(0), 2, "both unloaded");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testUnreadableFileIsNotOverwritten(GameTestHelper helper) throws IOException {
        StoreManager manager = newManager(helper);
        int id = IntegratedStorage.globalCounters.getNext(StoreManager.GLOBALCOUNTER_KEY);
        DimensionDataStorage storage = getStorage(helper);
        File file = storage.getDataFile(StoreManager.getName(id));
        Files.createDirectories(file.toPath().getParent());
        CompoundTag data = new CompoundTag();
        data.putInt(StoreSerializer.KEY_FORMAT_VERSION, StoreSerializer.FORMAT_VERSION + 1);
        data.putString(StoreSerializer.KEY_COMPONENT, "minecraft:itemstack");
        CompoundTag root = new CompoundTag();
        root.put("data", data);
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        NbtIo.writeCompressed(root, file.toPath());

        helper.assertTrue(manager.get(id) == null, "unreadable store is not loaded");
        storage.save();
        helper.assertValueEqual(NbtIo.readCompressed(file.toPath(), net.minecraft.nbt.NbtAccounter.unlimitedHeap()), root, "file is unchanged");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testStoreFilesAreInSubfolder(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.unloadIfUnused(id);
        IOUtilities.waitUntilIOWorkerComplete();
        File file = getStoreFile(helper, id);
        helper.assertTrue(file.exists(), "file exists");
        helper.assertValueEqual(file.getName(), "store_" + id + ".dat", "file name");
        helper.assertValueEqual(file.toPath().getParent(), getStoreFolder(helper), "file in store folder");
        helper.assertValueEqual(getStoreFolder(helper).getParent(), getStorage(helper).getDataFile("x").toPath().getParent(),
                "store folder in data folder");
        helper.assertTrue(getStorage(helper).getDataFile(StoreRegistry.NAME).toPath().startsWith(getStoreFolder(helper)), "registry in store folder");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testDeleteAfterUnloadRemovesFile(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.get(id, IngredientComponent.ITEMSTACK).insert(new ItemStack(Items.STONE, 10), false);

        // The asynchronous write of the unload is still pending
        manager.unloadIfUnused(id);
        manager.delete(id);
        manager.onSaved();
        manager.deleteSavedFiles();
        IOUtilities.waitUntilIOWorkerComplete();
        helper.assertTrue(!getStoreFile(helper, id).exists(), "file is deleted after the pending write");
        helper.assertTrue(manager.get(id) == null, "store is gone");
        helper.assertTrue(manager.getMeta(id) == null, "store is unregistered");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testDeletedStoreIsNotLoadedFromPendingFile(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.unloadIfUnused(id);
        IOUtilities.waitUntilIOWorkerComplete();
        helper.assertTrue(getStoreFile(helper, id).exists(), "file exists before deleting");

        manager.delete(id);
        IOUtilities.waitUntilIOWorkerComplete();
        helper.assertTrue(getStoreFile(helper, id).exists(), "file is kept until the next save");
        helper.assertTrue(manager.get(id) == null, "store is gone before its file is deleted");
        helper.assertTrue(!manager.isLoaded(id), "not loaded");

        manager.deleteSavedFiles();
        IOUtilities.waitUntilIOWorkerComplete();
        helper.assertTrue(getStoreFile(helper, id).exists(), "file is kept without a save");
        manager.onSaved();
        int deletedAfterSave = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.delete(deletedAfterSave);
        manager.deleteSavedFiles();
        IOUtilities.waitUntilIOWorkerComplete();
        helper.assertTrue(!getStoreFile(helper, id).exists(), "file is deleted after a save");
        helper.assertTrue(getStoreFile(helper, deletedAfterSave).exists(), "file of a store that was deleted after the save is kept");
        manager.onSaved();
        manager.deleteSavedFiles();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFullSaveDeletesFiles(GameTestHelper helper) {
        StoreManager manager = StoreManager.getInstance();
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.delete(id);
        IOUtilities.waitUntilIOWorkerComplete();
        helper.assertTrue(getStoreFile(helper, id).exists(), "file is kept until the next save");

        helper.getLevel().getServer().saveEverything(true, false, true);
        // The file is deleted at the end of the tick
        helper.runAfterDelay(1, () -> {
            IOUtilities.waitUntilIOWorkerComplete();
            helper.assertTrue(!getStoreFile(helper, id).exists(), "file is deleted after the save");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testMergedStoresSurviveCrash(GameTestHelper helper) {
        StoreManager manager = newManager(helper);
        int a = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.get(a, IngredientComponent.ITEMSTACK).insert(new ItemStack(Items.STONE, 10), false);
        int b = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.get(b, IngredientComponent.ITEMSTACK).insert(new ItemStack(Items.DIRT, 5), false);
        // Stand-in for the full save before the merge
        manager.unloadIfUnused(a);
        manager.unloadIfUnused(b);
        int merged = manager.merge(IntList.of(a, b), IngredientComponent.ITEMSTACK, 2000);
        IOUtilities.waitUntilIOWorkerComplete();

        // A crash before the next full save restores the battery items that were merged
        StoreManager restarted = newManager(helper);
        IIngredientStore<ItemStack, Integer> storeA = restarted.get(a, IngredientComponent.ITEMSTACK);
        IIngredientStore<ItemStack, Integer> storeB = restarted.get(b, IngredientComponent.ITEMSTACK);
        helper.assertTrue(storeA != null && storeA.getSlotQuantity(0) == 10, "first merged store is kept");
        helper.assertTrue(storeB != null && storeB.getSlotQuantity(0) == 5, "second merged store is kept");
        restarted.delete(a);
        restarted.delete(b);
        restarted.delete(merged);
        restarted.onSaved();
        restarted.deleteSavedFiles();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTempFilesAreRemovedOnFirstAccess(GameTestHelper helper) throws IOException {
        StoreManager manager = newManager(helper);
        int id = manager.create(IngredientComponent.ITEMSTACK, 1000);
        manager.unloadIfUnused(id);
        IOUtilities.waitUntilIOWorkerComplete();
        // Like the files of saves that were interrupted by a crash
        Path temp = getStoreFolder(helper).resolve("store_" + id + ".dat123.neoforge-tmp");
        Files.write(temp, new byte[] { 1, 2, 3 });

        newManager(helper).getRegistry();
        IOUtilities.waitUntilIOWorkerComplete();
        helper.assertTrue(!Files.exists(temp), "temp file is removed");
        helper.assertTrue(getStoreFile(helper, id).exists(), "store file is kept");
        helper.succeed();
    }

}
