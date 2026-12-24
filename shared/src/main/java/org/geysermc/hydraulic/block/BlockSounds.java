package org.geysermc.hydraulic.block;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import org.geysermc.pack.bedrock.resource.Blocks;
import org.geysermc.pack.bedrock.resource.Sounds;
import org.geysermc.pack.bedrock.resource.sounds.InteractiveSounds;
import org.geysermc.pack.bedrock.resource.sounds.blocksounds.Events;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

// TODO: Move into PackConverter
public final class BlockSounds {
    private static final String DEFAULT_GROUP = "stone";
    private static final String MINECRAFT = "minecraft";

    private static final Map<String, String> RENAMED = Map.ofEntries(
        Map.entry("wool", "cloth"),
        Map.entry("slime_block", "slime"),
        Map.entry("nether_bricks", "nether_brick"),
        Map.entry("netherite_block", "netherite"),
        Map.entry("moss", "moss_block"),
        Map.entry("amethyst", "amethyst_block"),
        Map.entry("coral_block", "coral"),
        Map.entry("vine", "vines"),
        Map.entry("weeping_vines", "vines"),
        Map.entry("twisting_vines", "vines"),
        Map.entry("frogspawn", "frog_spawn"),
        Map.entry("lily_pad", "grass"),
        Map.entry("wet_grass", "grass"),
        Map.entry("crop", "grass"),
        Map.entry("hard_crop", "grass"),
        Map.entry("leaf_litter", "grass"),
        Map.entry("cactus_flower", "grass"),
        Map.entry("rooted_dirt", "dirt"),
        Map.entry("small_dripleaf", "big_dripleaf"),
        Map.entry("nether_ore", "netherrack"),
        Map.entry("gilded_blackstone", "stone"),
        Map.entry("copper_golem_statue", "copper"),
        Map.entry("shelf", "wood"),
        Map.entry("dried_ghast", "stone"),
        Map.entry("empty", "normal"),
        Map.entry("cobweb", "normal")
    );

    private static final Map<ResourceKey<BlockSoundSet>, String> VANILLA = vanillaGroups();

    private final Map<String, Blocks> blocks = new LinkedHashMap<>();
    private final Map<String, org.geysermc.pack.bedrock.resource.sounds.BlockSounds> blockSounds = new LinkedHashMap<>();
    private final Map<String, org.geysermc.pack.bedrock.resource.sounds.interactivesounds.BlockSounds> interactiveSounds = new LinkedHashMap<>();

    /**
     * Creates a {@link BlockSounds} for the list of blocks.
     *
     * @param blocks the blocks
     * @return the sounds, to be written to the resource pack
     */
    @NotNull
    public static BlockSounds of(@NotNull List<Block> blocks, @NotNull LevelReader level) {
        BlockSounds sounds = new BlockSounds();
        Registry<BlockSoundSet> soundSets = level.registryAccess().lookupOrThrow(BlockSoundSets.WOOD.registryKey());
        for (Block block : blocks) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            Blocks entry = new Blocks();
            var soundSet = block.defaultBlockState().getSoundsAsHolder(level).orElse(null);
            ResourceKey<BlockSoundSet> soundSetKey = soundSet == null ? null : soundSet.unwrapKey().orElse(null);
            entry.sound(soundSet == null || soundSetKey == null ? DEFAULT_GROUP : sounds.group(soundSetKey, soundSet.value(), soundSets));
            sounds.blocks.put(id.toString(), entry);
        }
        return sounds;
    }

    /**
     * Gets the contents of {@code blocks.json}.
     *
     * @return the block definitions by block id, each giving its sound group
     */
    @NotNull
    public Map<String, Blocks> blocks() {
        return this.blocks;
    }

    /**
     * Gets the contents of {@code sounds.json}, defining the sound groups made for sound sets using a
     * mod's own sounds.
     *
     * @return the sounds, or null if every block uses one of Bedrock's
     */
    @Nullable
    public Sounds sounds() {
        if (this.blockSounds.isEmpty()) {
            return null;
        }

        InteractiveSounds interactive = new InteractiveSounds();
        interactive.blockSounds(this.interactiveSounds);

        Sounds sounds = new Sounds();
        sounds.blockSounds(this.blockSounds);
        sounds.interactiveSounds(interactive);
        return sounds;
    }

    @NotNull
    private String group(@NotNull ResourceKey<BlockSoundSet> key, @NotNull BlockSoundSet type, @NotNull Registry<BlockSoundSet> soundSets) {
        String vanilla = VANILLA.get(key);
        if (vanilla != null) {
            return vanilla;
        }

        Identifier sound = identifyingSound(type).orElse(null);
        if (sound == null) {
            return DEFAULT_GROUP;
        }

        // A sound set made from vanilla sounds plays like the vanilla set it borrows its sound from.
        // Bedrock doesn't know Java's sound event names, so a group of our own would be silent there.
        if (sound.getNamespace().equals(MINECRAFT)) {
            for (Map.Entry<ResourceKey<BlockSoundSet>, String> entry : VANILLA.entrySet()) {
                BlockSoundSet candidate = soundSets.getValue(entry.getKey());
                if (candidate != null && identifyingSound(candidate).filter(sound::equals).isPresent()) {
                    return entry.getValue();
                }
            }
            return DEFAULT_GROUP;
        }

        String group = sound.getNamespace() + "." + sound.getPath().replace('/', '.');
        if (!this.blockSounds.containsKey(group)) {
            this.define(group, type);
        }
        return group;
    }

    // Volumes and pitches scale the sound set's events in the same way as the former SoundType.
    private void define(@NotNull String group, @NotNull BlockSoundSet type) {
        float volume = type.volume();
        float pitch = type.pitch();

        Map<String, Events> events = new LinkedHashMap<>();
        addEvent(events, "break", type.breakSound(), (volume + 1f) / 2f, pitch * 0.8f);
        addEvent(events, "place", type.placeSound(), (volume + 1f) / 2f, pitch * 0.8f);
        addEvent(events, "hit", type.hitSound(), (volume + 1f) / 8f, pitch * 0.5f);
        org.geysermc.pack.bedrock.resource.sounds.BlockSounds blockSounds = new org.geysermc.pack.bedrock.resource.sounds.BlockSounds();
        blockSounds.events(events);
        this.blockSounds.put(group, blockSounds);

        Map<String, org.geysermc.pack.bedrock.resource.sounds.interactivesounds.blocksounds.Events> interactive = new LinkedHashMap<>();
        addInteractiveEvent(interactive, "step", type.stepSound(), volume * 0.15f, pitch);
        addInteractiveEvent(interactive, "fall", type.fallSound(), volume * 0.5f, pitch * 0.75f);
        addInteractiveEvent(interactive, "jump", type.stepSound(), volume * 0.12f, pitch);
        addInteractiveEvent(interactive, "land", type.fallSound(), volume * 0.18f, pitch);
        org.geysermc.pack.bedrock.resource.sounds.interactivesounds.BlockSounds interactiveSounds = new org.geysermc.pack.bedrock.resource.sounds.interactivesounds.BlockSounds();
        interactiveSounds.events(interactive);
        this.interactiveSounds.put(group, interactiveSounds);
    }

    private static void addEvent(Map<String, Events> events, String name, Optional<Holder<SoundEvent>> sound, float volume, float pitch) {
        sound.ifPresent(holder -> events.put(name, event(holder.value(), volume, pitch)));
    }

    private static void addInteractiveEvent(
        Map<String, org.geysermc.pack.bedrock.resource.sounds.interactivesounds.blocksounds.Events> events,
        String name, Optional<Holder<SoundEvent>> sound, float volume, float pitch
    ) {
        sound.ifPresent(holder -> events.put(name, interactiveEvent(holder.value(), volume, pitch)));
    }

    @NotNull
    private static Events event(@NotNull SoundEvent sound, float volume, float pitch) {
        Events event = new Events();
        event.sound(sound.location().toString());
        event.volume(new float[] { volume, volume });
        event.pitch(new float[] { pitch, pitch });
        return event;
    }

    @NotNull
    private static org.geysermc.pack.bedrock.resource.sounds.interactivesounds.blocksounds.Events interactiveEvent(@NotNull SoundEvent sound, float volume, float pitch) {
        org.geysermc.pack.bedrock.resource.sounds.interactivesounds.blocksounds.Events event = new org.geysermc.pack.bedrock.resource.sounds.interactivesounds.blocksounds.Events();
        event.sound(sound.location().toString());
        event.volume(new float[] { volume, volume });
        event.pitch(new float[] { pitch, pitch });
        return event;
    }

    // Any of a set's sounds may be missing, so take the first it has, preferring the break sound.
    private static Optional<Identifier> identifyingSound(@NotNull BlockSoundSet type) {
        return type.breakSound()
            .or(type::placeSound)
            .or(type::hitSound)
            .or(type::stepSound)
            .or(type::fallSound)
            .map(holder -> holder.value().location());
    }

    @NotNull
    private static Map<ResourceKey<BlockSoundSet>, String> vanillaGroups() {
        Map<ResourceKey<BlockSoundSet>, String> groups = new LinkedHashMap<>();
        for (Field field : BlockSoundSets.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !ResourceKey.class.isAssignableFrom(field.getType())) {
                continue;
            }

            try {
                @SuppressWarnings("unchecked")
                ResourceKey<BlockSoundSet> key = (ResourceKey<BlockSoundSet>) field.get(null);
                if (key.identifier().getNamespace().equals(MINECRAFT)) {
                    String name = field.getName().toLowerCase(Locale.ROOT);
                    groups.putIfAbsent(key, RENAMED.getOrDefault(name, name));
                }
            } catch (IllegalAccessException ignored) {
            }
        }
        return groups;
    }
}
