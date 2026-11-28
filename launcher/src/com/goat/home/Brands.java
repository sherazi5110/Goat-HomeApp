package com.goat.home;

import java.util.Locale;

/**
 * The look of a streaming-service tile, for extensions named after a service ("Netflix", "Prime Video",
 * "Disney+ Hotstar"…): the service's own tile artwork where there is one, else its colours and name.
 */
final class Brands {
    private static final String K = "https://imkaptain.github.io/nuvio-assets/assets/images/";
    private static final String A = "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/";

    static final class Brand {
        final String key;
        /** Background colour (and the second colour of its gradient). */
        final int color, color2;
        /** The service's tile artwork, or null: then [word] in [text] colour on the background. */
        final String cover;
        final String word;
        final int text;

        Brand(String key, int color, String cover) { this(key, color, 0xFF08090C, cover, null, 0xFFFFFFFF); }

        Brand(String key, int color, int color2, String cover, String word, int text) {
            this.key = key; this.color = color; this.color2 = color2; this.cover = cover; this.word = word; this.text = text;
        }
    }

    private static final Brand[] ALL = {
            // The order matters: "disney hotstar" must match hotstar before disney.
            new Brand("hotstar", 0xFF0C1F4F, 0xFF06091A, null, "Disney+\nhotstar", 0xFFFFFFFF),
            new Brand("jiohotstar", 0xFF0C1F4F, 0xFF06091A, null, "JioHotstar", 0xFFFFFFFF),
            new Brand("netflix", 0xFFE50914, K + "49571953.webp"),
            new Brand("appletv", 0xFF9A9AA2, K + "4d8f0a8f.webp"),
            new Brand("hulu", 0xFF1CE783, K + "3a4d1b46.webp"),
            new Brand("prime", 0xFF1A98FF, K + "5c86c888.webp"),
            new Brand("amc", 0xFF16B3A6, A + "amcplus/amcplus-cover.png"),
            new Brand("crave", 0xFF1E8CFF, A + "crave/crave-cover.png"),
            new Brand("criterion", 0xFF8A8A8A, A + "criterion-channel/criterion-channel-cover.png"),
            new Brand("crunchyroll", 0xFFF47521, K + "129a4038.webp"),
            new Brand("curiosity", 0xFFF2B33D, A + "curiosity-stream/curiosity-stream-cover.png"),
            new Brand("discovery", 0xFF2175D9, K + "dbed63f2.webp"),
            new Brand("disney", 0xFF1A3DBE, K + "b8c0d25b.webp"),
            new Brand("hayu", 0xFFFF2D6F, A + "hayu/hayu-cover.png"),
            new Brand("max", 0xFF2B3DF5, K + "b59babf1.webp"),
            new Brand("magellan", 0xFF35C2E8, A + "magellan/magellan-cover.png"),
            new Brand("mgm", 0xFFC8A55A, K + "d490e713.webp"),
            new Brand("mubi", 0xFF1032D8, K + "7c4bd708.webp"),
            new Brand("paramount", 0xFF0064FF, A + "paramount-plus/paramount-plus-cover.png"),
            new Brand("peacock", 0xFFE8E8E8, K + "970b675f.webp"),
            new Brand("pluto", 0xFFFF3EA5, A + "pluto-tv/pluto-tv-cover.png"),
            new Brand("shudder", 0xFFE01C1C, K + "99e24ce1.webp"),
            new Brand("starz", 0xFF8BE04F, K + "9e92f9b6.webp"),
            new Brand("tubi", 0xFF7A00F5, A + "tubi/tubi-cover.png"),
            // Services without tile artwork: their colours and name.
            new Brand("marvel", 0xFFEC1D24, 0xFF8E0E12, null, "MARVEL", 0xFFFFFFFF),
            new Brand("pixar", 0xFF101317, 0xFF2A2F36, null, "PIXAR", 0xFFFFFFFF),
            new Brand("starwars", 0xFF000000, 0xFF14161C, null, "STAR\nWARS", 0xFFFFE81F),
            new Brand("nationalgeographic", 0xFF111111, 0xFF000000, null, "National\nGeographic", 0xFFFFCE00),
            new Brand("jiocinema", 0xFFD9008D, 0xFF5A0B6E, null, "JioCinema", 0xFFFFFFFF),
            new Brand("zee5", 0xFF8230C6, 0xFF2A0F45, null, "ZEE5", 0xFFFFFFFF),
            new Brand("sonyliv", 0xFF0E0E0E, 0xFF2A2A2A, null, "SonyLIV", 0xFFFFFFFF),
            new Brand("youtube", 0xFFFF0000, 0xFF7A0000, null, "YouTube", 0xFFFFFFFF),
            new Brand("aha", 0xFFFF6A00, 0xFF7A2E00, null, "aha", 0xFFFFFFFF),
            new Brand("sunnxt", 0xFFF7A600, 0xFF6B4300, null, "SunNXT", 0xFF111111),
            new Brand("mxplayer", 0xFF0E8BF1, 0xFF06345C, null, "MX Player", 0xFFFFFFFF),
            new Brand("viki", 0xFF1E9BF0, 0xFF0A3C66, null, "Viki", 0xFFFFFFFF),
            new Brand("hbo", 0xFF2B3DF5, K + "b59babf1.webp"),
    };

    private Brands() {}

    /** The brand an extension's name refers to, or null. */
    static Brand find(String name) {
        String n = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (n.isEmpty()) return null;
        for (Brand b : ALL) {
            if (b.key.equals("max") && !(n.equals("max") || n.startsWith("hbomax"))) continue;
            if (b.key.equals("prime") && !(n.contains("prime") || n.contains("amazon"))) continue;
            if (b.key.equals("appletv") && !(n.contains("appletv") || n.equals("apple"))) continue;
            if (b.key.equals("hotstar") && !(n.contains("hotstar") && !n.contains("jio"))) continue;
            if (b.key.equals("jiohotstar") && !n.contains("jiohotstar")) continue;
            if (n.contains(b.key)) return b;
        }
        return null;
    }
}
