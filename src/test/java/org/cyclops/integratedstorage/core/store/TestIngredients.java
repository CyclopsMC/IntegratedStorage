package org.cyclops.integratedstorage.core.store;

import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientSerializer;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponentCategoryType;

import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A minimal ingredient component that does not depend on Minecraft's registries,
 * with instances that behave like item stacks: a type compared by reference, optional data, and a quantity.
 * @author rubensworks
 */
public class TestIngredients {

    public static final int ANY = 0;
    public static final int TYPE = 1;
    public static final int DATA = 2;
    public static final int QUANTITY = 4;
    public static final int EXACT = TYPE | DATA | QUANTITY;

    public static final IngredientComponent<TestStack, Integer> COMPONENT = new IngredientComponent<>(
            Identifier.parse("integratedstorage:test_stack"), new Matcher(), new Serializer(), Lists.newArrayList(
            new IngredientComponentCategoryType<>(Identifier.parse("integratedstorage:test_stack/type"),
                    TestType.class, true, TestStack::type, TYPE, false),
            new IngredientComponentCategoryType<>(Identifier.parse("integratedstorage:test_stack/quantity"),
                    Long.class, false, TestStack::count, QUANTITY, true),
            new IngredientComponentCategoryType<>(Identifier.parse("integratedstorage:test_stack/data"),
                    String.class, false, TestStack::data, DATA, false)
    ));

    public static final Codec<TestStack> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.STRING.fieldOf("type").forGetter(stack -> stack.type().getName()),
            Codec.STRING.fieldOf("data").forGetter(TestStack::data),
            Codec.LONG.fieldOf("count").forGetter(TestStack::count)
    ).apply(builder, (type, data, count) -> new TestStack(TestType.of(type), data, count)));

    public static final StreamCodec<RegistryFriendlyByteBuf, TestStack> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, stack -> stack.type().getName(),
            ByteBufCodecs.STRING_UTF8, TestStack::data,
            ByteBufCodecs.VAR_LONG, TestStack::count,
            (type, data, count) -> new TestStack(TestType.of(type), data, count)
    );

    public static final TestType EMPTY = TestType.of("");
    public static final TestType STONE = TestType.of("stone");
    public static final TestType DIRT = TestType.of("dirt");
    public static final TestType SAND = TestType.of("sand");

    public static void assertThrows(Class<? extends Throwable> type, Runnable runnable) {
        try {
            runnable.run();
        } catch (Throwable e) {
            if (type.isInstance(e)) {
                return;
            }
            throw new AssertionError("Expected " + type.getName() + " but got " + e, e);
        }
        throw new AssertionError("Expected " + type.getName() + " to be thrown");
    }

    public static TestStack stack(TestType type, long count) {
        return new TestStack(type, "", count);
    }

    public static TestStack stack(TestType type, String data, long count) {
        return new TestStack(type, data, count);
    }

    /**
     * A type that is only equal to itself, like an item.
     */
    public static final class TestType {
        private static final Map<String, TestType> TYPES = new ConcurrentHashMap<>();

        private final String name;

        private TestType(String name) {
            this.name = name;
        }

        public static TestType of(String name) {
            return TYPES.computeIfAbsent(name, TestType::new);
        }

        public String getName() {
            return name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public static record TestStack(TestType type, String data, long count) {
        public TestStack withCount(long count) {
            return new TestStack(type, data, count);
        }

        @Override
        public String toString() {
            return count + "x" + type + (data.isEmpty() ? "" : "{" + data + "}");
        }
    }

    public static class Matcher implements IIngredientMatcher<TestStack, Integer> {

        private static final TestStack EMPTY_STACK = new TestStack(EMPTY, "", 0);
        private static final Comparator<TestStack> COMPARATOR = Comparator
                .comparing((TestStack stack) -> stack.type().getName())
                .thenComparing(TestStack::data)
                .thenComparingLong(TestStack::count);

        @Override
        public boolean isInstance(Object object) {
            return object instanceof TestStack;
        }

        @Override
        public Integer getAnyMatchCondition() {
            return ANY;
        }

        @Override
        public Integer getExactMatchCondition() {
            return EXACT;
        }

        @Override
        public Integer getQuantityMatchCondition() {
            return QUANTITY;
        }

        @Override
        public Integer getExactMatchNoQuantityCondition() {
            return TYPE | DATA;
        }

        @Override
        public Integer withCondition(Integer matchCondition, Integer with) {
            return matchCondition | with;
        }

        @Override
        public Integer withoutCondition(Integer matchCondition, Integer without) {
            return matchCondition & ~without;
        }

        // Like the item and fluid matchers, this checks for any overlap
        @Override
        public boolean hasCondition(Integer matchCondition, Integer searchCondition) {
            return (matchCondition & searchCondition) > 0;
        }

        @Override
        public boolean matches(TestStack a, TestStack b, Integer matchCondition) {
            return ((matchCondition & TYPE) == 0 || a.type() == b.type())
                    && ((matchCondition & DATA) == 0 || a.data().equals(b.data()))
                    && ((matchCondition & QUANTITY) == 0 || a.count() == b.count());
        }

        @Override
        public TestStack getEmptyInstance() {
            return EMPTY_STACK;
        }

        @Override
        public TestStack getNonEmptyInstance() {
            return new TestStack(TestType.of("a"), "", 1);
        }

        @Override
        public boolean isEmpty(TestStack instance) {
            return instance.count() <= 0 || instance.type() == EMPTY;
        }

        @Override
        public int hash(TestStack instance) {
            return Objects.hash(instance.type(), instance.data(), instance.count());
        }

        @Override
        public TestStack copy(TestStack instance) {
            return instance;
        }

        @Override
        public long getQuantity(TestStack instance) {
            return instance.count();
        }

        @Override
        public TestStack withQuantity(TestStack instance, long quantity) {
            if (quantity > getMaximumQuantity()) {
                throw new ArithmeticException("Quantity " + quantity + " is too large");
            }
            return new TestStack(instance.type(), instance.data(), quantity);
        }

        @Override
        public long getMaximumQuantity() {
            return Integer.MAX_VALUE;
        }

        @Override
        public int compare(TestStack a, TestStack b) {
            return COMPARATOR.compare(a, b);
        }

        @Override
        public int conditionCompare(Integer a, Integer b) {
            return Integer.compare(a, b);
        }

        @Override
        public String localize(TestStack instance) {
            return instance.toString();
        }

        @Override
        public MutableComponent getDisplayName(TestStack instance) {
            return null;
        }

        @Override
        public String toString(TestStack instance) {
            return instance.toString();
        }
    }

    public static class Serializer implements IIngredientSerializer<TestStack, Integer> {

        // Types starting with "unserializable" fail to serialize, and types starting with "missing" fail to deserialize
        @Override
        public void serializeInstance(ValueOutput output, TestStack instance) {
            if (instance.type().getName().startsWith("unserializable")) {
                throw new IllegalStateException("Can not serialize " + instance);
            }
            output.putString("Type", instance.type().getName());
            output.putString("Data", instance.data());
            output.putLong("Count", instance.count());
        }

        @Override
        public TestStack deserializeInstance(ValueInput input) throws IllegalArgumentException {
            String type = input.getString("Type").orElseThrow(() -> new IllegalArgumentException("Missing type"));
            if (type.startsWith("missing")) {
                throw new IllegalArgumentException("Unknown type " + type);
            }
            return new TestStack(TestType.of(type), input.getStringOr("Data", ""), input.getLongOr("Count", 0));
        }

        @Override
        public Tag serializeCondition(Integer matchCondition) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Integer deserializeCondition(Tag tag) throws IllegalArgumentException {
            throw new UnsupportedOperationException();
        }
    }

}
