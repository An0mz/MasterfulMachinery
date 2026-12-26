package io.ticticboom.mods.mm.compat.jei.ingredient;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.ticticboom.mods.mm.compat.jei.ingredient.create.CreateRotationStack;
import io.ticticboom.mods.mm.compat.jei.ingredient.emc.EmcStack;
import io.ticticboom.mods.mm.compat.jei.ingredient.energy.EnergyStack;
import io.ticticboom.mods.mm.compat.jei.ingredient.entity.EntityIngredient;
import io.ticticboom.mods.mm.compat.jei.ingredient.essentia.EssentiaStack;
import io.ticticboom.mods.mm.compat.jei.ingredient.ether.EtherStack;
import io.ticticboom.mods.mm.compat.jei.ingredient.heat.HeatStack;
import io.ticticboom.mods.mm.compat.jei.ingredient.mana.BotaniaManaStack;
import io.ticticboom.mods.mm.compat.jei.ingredient.matter.MatterIngredient;
import io.ticticboom.mods.mm.compat.jei.ingredient.pncr.PneumaticAirStack;
import io.ticticboom.mods.mm.compat.jei.ingredient.radiation.RadiationIngredient;
import io.ticticboom.mods.mm.compat.jei.ingredient.source.ArsSourceStack;
import io.ticticboom.mods.mm.compat.jei.ingredient.starlight.StarlightIngredient;
import io.ticticboom.mods.mm.port.entity.EntityGroup;
import net.minecraft.resources.Identifier;

import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

public final class MMIngredientCodecs {
    public static final Codec<EnergyStack> ENERGY = longRange(EnergyStack::min, EnergyStack::max, EnergyStack::new);
    public static final Codec<EmcStack> EMC = longRange(EmcStack::min, EmcStack::max, EmcStack::new);
    public static final Codec<EtherStack> ETHER = longRange(EtherStack::min, EtherStack::max, EtherStack::new);
    public static final Codec<BotaniaManaStack> MANA = Codec.INT.xmap(BotaniaManaStack::new, BotaniaManaStack::mana);
    public static final Codec<HeatStack> HEAT = Codec.INT.xmap(HeatStack::new, HeatStack::amount);
    public static final Codec<CreateRotationStack> ROTATION = Codec.FLOAT.xmap(CreateRotationStack::new, CreateRotationStack::speed);

    public static final Codec<PneumaticAirStack> AIR = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("air").forGetter(PneumaticAirStack::air),
            Codec.FLOAT.fieldOf("pressure").forGetter(PneumaticAirStack::pressure)
    ).apply(i, PneumaticAirStack::new));

    public static final Codec<ArsSourceStack> SOURCE = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("min").forGetter(ArsSourceStack::min),
            Codec.INT.fieldOf("max").forGetter(ArsSourceStack::max)
    ).apply(i, ArsSourceStack::new));

    public static final Codec<MatterIngredient> MATTER = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("matter").forGetter(MatterIngredient::matter),
            Codec.INT.fieldOf("amount").forGetter(MatterIngredient::amount),
            Codec.INT.fieldOf("color").forGetter(MatterIngredient::color)
    ).apply(i, MatterIngredient::new));

    public static final Codec<RadiationIngredient> RADIATION = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("isotope").forGetter(r -> Optional.ofNullable(r.isotope())),
            Codec.DOUBLE.fieldOf("min").forGetter(RadiationIngredient::min),
            Codec.DOUBLE.fieldOf("max").forGetter(RadiationIngredient::max)
    ).apply(i, (isotope, min, max) -> new RadiationIngredient(isotope.orElse(null), min, max)));

    public static final Codec<StarlightIngredient> STARLIGHT = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.optionalFieldOf("constellation").forGetter(s -> Optional.ofNullable(s.constellation())),
            Codec.INT.fieldOf("min").forGetter(StarlightIngredient::min),
            Codec.INT.fieldOf("max").forGetter(StarlightIngredient::max)
    ).apply(i, (constellation, min, max) -> new StarlightIngredient(constellation.orElse(null), min, max)));

    public static final Codec<EssentiaStack> ESSENTIA = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("aspect").forGetter(EssentiaStack::aspect),
            Codec.INT.fieldOf("min").forGetter(EssentiaStack::min),
            Codec.INT.fieldOf("max").forGetter(EssentiaStack::max)
    ).apply(i, EssentiaStack::new));

    public static final Codec<EntityIngredient> ENTITY = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.optionalFieldOf("id").forGetter(e -> Optional.ofNullable(e.id())),
            Codec.BOOL.optionalFieldOf("tag", false).forGetter(EntityIngredient::tag),
            Codec.STRING.xmap(EntityGroup::parse, EntityGroup::serialize).optionalFieldOf("group").forGetter(e -> Optional.ofNullable(e.group())),
            Codec.INT.optionalFieldOf("amount", 1).forGetter(EntityIngredient::amount)
    ).apply(i, (id, tag, group, amount) -> new EntityIngredient(id.orElse(null), tag, group.orElse(null), amount)));

    private MMIngredientCodecs() {
    }

    private static <T> Codec<T> longRange(Function<T, Long> min, Function<T, Long> max, BiFunction<Long, Long, T> create) {
        return RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("min").forGetter(min),
                Codec.LONG.fieldOf("max").forGetter(max)
        ).apply(i, create));
    }
}
