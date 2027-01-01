package animedraft;

import java.util.HashMap;
import java.util.Map;

/** Element, colour and shape of every ability (matches the plugin). */
final class FxArt {
    record Look(String element, String shape, int color) {}

    private static final Map<String, Look> LOOKS = new HashMap<>();

    private static void add(String key, String element, String shape, int color) {
        LOOKS.put(key, new Look(element, shape, color));
    }

    static {
        add("sihir_hitam_cahaya", "light", "orb", 0xFFFFF6C0);
        add("petir_kuning", "volt", "bolt", 0xFFFFE600);
        add("sky_authority", "sky", "pillar", 0xFFC9A0FF);
        add("air_es", "ice", "spikes", 0xFF9FE8FF);
        add("henti_waktu", "time", "cage", 0xFFFFC830);
        add("flameguard", "fire", "dome", 0xFFFF6A00);
        add("serap_sihir", "metal", "vortex", 0xFFDDE6F0);
        add("chaos", "chaos", "orb", 0xFFFF1030);
        add("cahaya_pemurni", "light", "vortex", 0xFFFFF6C0);
        add("sihir_hitam", "dark", "orb", 0xFF7A1FD0);
        add("petir_es", "storm", "bolt", 0xFF30A0FF);
        add("primordial", "fire", "meteor", 0xFFFF6A00);
        add("sulur_gelap", "dark", "cage", 0xFF7A1FD0);
        add("gravitasi", "gravity", "meteor", 0xFF8A5CFF);
        add("aura_master", "aura", "slash", 0xFF40FFF0);
        add("panggilan_kematian", "death", "pillar", 0xFFA040FF);
        add("mending", "nature", "vortex", 0xFF40FF60);
        add("api_elheims", "fire", "orb", 0xFFFF6A00);
        add("kristal_takdir", "amethyst", "dome", 0xFFC060FF);
        add("cermin_raja", "sapphire", "dome", 0xFF2050FF);
        add("the_reborn", "chaos", "pillar", 0xFFFF1030);
        add("taring_zerberus", "earth", "slash", 0xFFC08040);
        add("api_vermilion", "fire", "meteor", 0xFFFF6A00);
        add("batu_philosopher", "ruby", "vortex", 0xFFFF2050);
        add("sihir_hewan", "nature", "slash", 0xFF40FF60);
        add("bayang_ren", "dark", "slash", 0xFF7A1FD0);
        add("titah_blane", "topaz", "cage", 0xFFFFA820);
        add("bunga_vermilion", "ruby", "vortex", 0xFFFF2050);
        add("bumi_zerberus", "earth", "dome", 0xFFC08040);
        add("angin_michan", "wind", "slash", 0xFFD8FFF0);
        add("tombak_okims", "metal", "spikes", 0xFFDDE6F0);
        add("vajra", "volt", "bolt", 0xFFFFE600);
        add("tinju_batu", "earth", "meteor", 0xFFC08040);
        add("alat_ruang", "gravity", "cage", 0xFF8A5CFF);
        add("auman", "earth", "spikes", 0xFFC08040);
        add("hati_zifa", "ruby", "vortex", 0xFFFF2050);
        add("zirah_firman", "metal", "dome", 0xFFDDE6F0);
        add("meriam_jorge", "aura", "orb", 0xFF40FFF0);
        add("gempa_tapac", "earth", "spikes", 0xFFC08040);
        add("kontrak_belial", "blood", "pillar", 0xFFD0102A);
        add("mata_stolas", "sky", "cage", 0xFFC9A0FF);
        add("embun_lia", "water", "vortex", 0xFF2E7BFF);
        add("palu_mabros", "metal", "meteor", 0xFFDDE6F0);
        add("berkah_olvia", "nature", "dome", 0xFF40FF60);
        add("panah_ara", "light", "slash", 0xFFFFF6C0);
        add("bilah_yura", "wind", "slash", 0xFFD8FFF0);
        add("ombak_alwi", "water", "orb", 0xFF2E7BFF);
        add("bara_alvin", "fire", "slash", 0xFFFF6A00);
        add("perisai_alex", "emerald", "dome", 0xFF20FF80);
        add("domba_jeb", "topaz", "vortex", 0xFFFFA820);
        add("doa_agnes", "light", "vortex", 0xFFFFF6C0);
        add("langkah_agil", "volt", "slash", 0xFFFFE600);
        add("pedang_alaric", "metal", "slash", 0xFFDDE6F0);
        add("es_vania", "ice", "spikes", 0xFF9FE8FF);
        add("rumus_matem", "spirit", "cage", 0xFF40D8FF);
        add("vonis_yama", "death", "pillar", 0xFFA040FF);
        add("batu_amethyst", "amethyst", "spikes", 0xFFC060FF);
        add("batu_ruby", "ruby", "meteor", 0xFFFF2050);
        add("batu_sapphire", "sapphire", "bolt", 0xFF2050FF);
        add("batu_emerald", "emerald", "dome", 0xFF20FF80);
        add("batu_jade", "jade", "vortex", 0xFF60E0B0);
        add("batu_topaz", "topaz", "pillar", 0xFFFFA820);
        add("kebangkitan", "jade", "vortex", 0xFF60E0B0);
        add("petir_olympus", "volt", "bolt", 0xFFFFE600);
        add("tembok_camelot", "topaz", "dome", 0xFFFFA820);
        add("excalibur", "light", "pillar", 0xFFFFF6C0);
        add("danau_suci", "water", "vortex", 0xFF2E7BFF);
        add("pesona_helen", "ruby", "cage", 0xFFFF2050);
        add("neraka_ifrit", "fire", "meteor", 0xFFFF6A00);
        add("perintah_notch", "light", "meteor", 0xFFFFF6C0);
    }

    static Look of(String key) {
        return LOOKS.getOrDefault(key, new Look("light", "orb", 0xFFFFF6C0));
    }
}
