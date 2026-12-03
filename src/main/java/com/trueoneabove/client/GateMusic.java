package com.trueoneabove.client;

import com.trueoneabove.TOAConfig;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * The Gate's music: starts with the cast, keeps playing through the wait, and ends (a second's fade) as the last
 * sword lands (or quickly, if the Gate ends early). The track is the sound event trueoneabove:gate_music (shipped with the
 * mod; a resource pack can replace it). Not positional: it's the film's score.
 */
final class GateMusic extends AbstractTickableSoundInstance {
    static final ResourceLocation ID = new ResourceLocation(TrueOneAboveMod.MODID, "gate_music");
    private static final SoundEvent EVENT = SoundEvent.createVariableRangeEvent(ID);
    private static GateMusic playing;

    private final GateClient.G g;
    private final float base;

    private GateMusic(GateClient.G g, float base) {
        super(EVENT, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.g = g;
        this.base = base;
        this.looping = false;
        this.delay = 0;
        this.volume = base;
        this.pitch = 1.0F;
        this.relative = true;
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.x = 0.0D; this.y = 0.0D; this.z = 0.0D;
    }

    static void start(GateClient.G g) {
        if (!TOAConfig.GATE_MUSIC.get()) return;
        float v = TOAConfig.GATE_MUSIC_VOLUME.get().floatValue();
        if (v <= 0.001f) return;
        Minecraft mc = Minecraft.getInstance();
        // one score at a time: a new Gate starts it over
        if (playing != null) playing.end();
        mc.getMusicManager().stopPlaying();
        playing = new GateMusic(g, v);
        mc.getSoundManager().play(playing);
    }

    /** That Gate is gone entirely: its music stops (normally it has already faded out). */
    static void gone(GateClient.G g) {
        if (playing != null && playing.g == g) playing.end();
    }

    static void stopAll() {
        if (playing != null) playing.end();
    }

    private void end() {
        if (playing == this) playing = null;
        Minecraft.getInstance().getSoundManager().stop(this);
        if (!isStopped()) stop();
    }

    @Override
    public void tick() {
        float t = GateClient.story(g, 0f);
        // it ends as the last sword lands (the last of the ring, if there is one): a second's fade
        int last = GateClient.FINALE_HIT + (g.flank[com.trueoneabove.Gate.RING - 1] != null ? com.trueoneabove.Gate.FLANK_LAST : 0);
        float fade = 1f - Fx.smooth((t - last) / 20f);
        if (g.end >= 0 && !g.finaleHit) fade = Math.min(fade, 1f - (ClientState.tick - g.end) / 30f);
        if (fade <= 0.001f) {
            volume = 0f;
            if (playing == this) playing = null;
            stop();
            return;
        }
        volume = base * fade;
    }

    @Override
    public boolean canStartSilent() { return true; }
}
