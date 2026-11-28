package com.goat.home;

import java.util.Locale;

/**
 * The look of a streaming service, for extensions named after one ("Netflix", "Prime Video", "Disney+ Hotstar"…):
 * its tile artwork (or colours and name), its logo, a wide background banner for Home and its focus animation.
 */
public final class Brands {
    static final class Brand {
        final String key;
        /** Background colours of the tile. */
        final int color, color2;
        /** Tile artwork, or null: then [word] in [text] colour on the colours. */
        final String cover, word;
        final int text;
        /** The service's logo, its wide background banner and the animation shown on its tile (any can be null). */
        final String logo, hero, gif;

        Brand(String key, int color, String cover, String logo, String hero, String gif) {
            this(key, color, 0xFF08090C, cover, null, 0xFFFFFFFF, logo, hero, gif);
        }

        Brand(String key, int color, int color2, String cover, String word, int text, String logo, String hero, String gif) {
            this.key = key; this.color = color; this.color2 = color2; this.cover = cover; this.word = word; this.text = text;
            this.logo = logo; this.hero = hero; this.gif = gif;
        }
    }

    private static final String P = "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/";
    private static final String BD = "/backdrops/t2_flat_1080p.jpg";

    private static final Brand[] ALL = {
            // The order matters: "disney hotstar" must match hotstar before disney.
            new Brand("hotstar", 0xFF0C1F4F, 0xFF06091A, null, "Disney+\nhotstar", 0xFFFFFFFF, null, P + "providers/337-disney-plus" + BD, null),
            new Brand("jiohotstar", 0xFF0C1F4F, 0xFF06091A, null, "JioHotstar", 0xFFFFFFFF, null, P + "providers/337-disney-plus" + BD, null),
            new Brand("netflix", 0xFFE50914, "https://imkaptain.github.io/nuvio-assets/assets/images/49571953.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/networks/213-netflix/logos/color/213_color_1.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/networks/213-netflix/backdrops/t2_flat_1080p.jpg", "https://64.media.tumblr.com/9f93a9fc2e02fb466eb02a7d2247cb6e/a5b604d3737fc559-49/s500x750/403804744183922f6091d48139021fc3da22f786.gifv"),
            new Brand("appletv", 0xFF9A9AA2, "https://imkaptain.github.io/nuvio-assets/assets/images/4d8f0a8f.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/networks/2552-apple-tv/logos/color/2552_color_1.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/networks/2552-apple-tv/backdrops/t2_flat_1080p.jpg", "https://64.media.tumblr.com/d717319220a7d26bdaa88e72f6f76889/d9a7a808f588d8f4-63/s500x750/959b0ca57f53153b2ca9adaf414859e45e3734e6.gifv"),
            new Brand("hulu", 0xFF1CE783, "https://imkaptain.github.io/nuvio-assets/assets/images/3a4d1b46.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/networks/453-hulu/logos/color/453_color_1.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/15-hulu/backdrops/t2_flat_1080p.jpg", "https://64.media.tumblr.com/3a7015de27b570e421a0182a66d0a69b/0ec3a7379449b39d-2d/s1280x1920/962f0dcfa0a2458bd6bf923ff47776f2404bf43a.gifv"),
            new Brand("prime", 0xFF1A98FF, "https://imkaptain.github.io/nuvio-assets/assets/images/5c86c888.webp", "https://imkaptain.github.io/nuvio-assets/assets/images/f9b1d40a.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/9-amazon-prime-video/backdrops/t2_flat_1080p.jpg", "https://64.media.tumblr.com/5c5ed8bf948c5b3ca63a11544b94c720/55dbe5d6db4b66a5-bf/s500x750/d6686beaab57aa152f1b92a4562f757a1c522a2f.gifv"),
            new Brand("amc", 0xFF16B3A6, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/amcplus/amcplus-cover.png", "https://raw.githubusercontent.com/ImKaptain/nuvio-assets/main/collections/providers/526-amc/logos/color/4661_amc_1.png", "https://raw.githubusercontent.com/ImKaptain/nuvio-assets/main/collections/providers/526-amc/backdrops/t2_flat_1080p.jpg", "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/amcplus/amcplus-hover.gif"),
            new Brand("crave", 0xFF1E8CFF, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/crave/crave-cover.png", null, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/crave/crave-backdrop.jpg", "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/crave/crave-hover.gif"),
            new Brand("criterion", 0xFF8A8A8A, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/criterion-channel/criterion-channel-cover.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/258-criterion-channel/logos/white/258_white_1.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/258-criterion-channel/backdrops/t2_flat_1080p.jpg", "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/criterion-channel/criterion-channel-hover.gif"),
            new Brand("crunchyroll", 0xFFF47521, "https://imkaptain.github.io/nuvio-assets/assets/images/129a4038.webp", "https://upload.wikimedia.org/wikipedia/commons/thumb/d/de/Crunchyroll_logo_2024.png/960px-Crunchyroll_logo_2024.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/283-crunchyroll/backdrops/t2_flat_1080p.jpg", "https://cdn.dribbble.com/userupload/42119533/file/original-3c24d9649543096949cc4262451501b7.gif"),
            new Brand("curiosity", 0xFFF2B33D, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/curiosity-stream/curiosity-stream-cover.png", "https://upload.wikimedia.org/wikipedia/commons/thumb/3/37/CuriosityStream.svg/960px-CuriosityStream.svg.png", "https://imkaptain.github.io/nuvio-assets/assets/images/dce3256c.webp", "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/curiosity-stream/curiosity-stream-hover.gif"),
            new Brand("discovery", 0xFF2175D9, "https://imkaptain.github.io/nuvio-assets/assets/images/dbed63f2.webp", "https://imkaptain.github.io/nuvio-assets/assets/images/4676e4ff.webp", "https://imkaptain.github.io/nuvio-assets/assets/images/8815e841.webp", "https://max-streams.gleeze.com/images/Discovery.gif"),
            new Brand("disney", 0xFF1A3DBE, "https://imkaptain.github.io/nuvio-assets/assets/images/b8c0d25b.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/networks/2739-disney/logos/color/2739_color_4.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/337-disney-plus/backdrops/t2_flat_1080p.jpg", "https://64.media.tumblr.com/ca6dc6d4e8a260c0c5f40c47c7334e57/eb71329b4dc482d5-50/s500x750/e9e82c5bca839be289f3d87863141ebf6d7fca28.gifv"),
            new Brand("hayu", 0xFFFF2D6F, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/hayu/hayu-cover.png", null, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/hayu/hayu-backdrop.jpg", "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/hayu/hayu-hover.gif"),
            new Brand("max", 0xFF2B3DF5, "https://imkaptain.github.io/nuvio-assets/assets/images/b59babf1.webp", "https://imkaptain.github.io/nuvio-assets/assets/images/6e4c10d3.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/1899-hbo-max/backdrops/t2_flat_1080p.jpg", "https://64.media.tumblr.com/cca7a86d443a0bc88536a2ad6ce72aec/b495f88d5c1df470-a2/s640x960/4cb9b614191d17d02c946b4ca59548cd333c06fd.gifv"),
            new Brand("magellan", 0xFF35C2E8, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/magellan/magellan-cover.png", null, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/magellan/magellan-backdrop.jpg", "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/magellan/magellan-hover.gif"),
            new Brand("mgm", 0xFFC8A55A, "https://imkaptain.github.io/nuvio-assets/assets/images/d490e713.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/networks/6219-mgm/logos/color/6219_color_1.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/34-mgm-plus/backdrops/t2_flat_1080p.jpg", "https://64.media.tumblr.com/9f43b185411e18d71444c9a5a5a79632/5d68ae94e9917470-70/s500x750/0871e87c17045759735ef64c26703c71b585bfb0.gifv"),
            new Brand("mubi", 0xFF1032D8, "https://imkaptain.github.io/nuvio-assets/assets/images/7c4bd708.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/companies/204957-mubi/logos/white/204957_white_2.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/companies/204957-mubi/backdrops/t2_flat_1080p.jpg", "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/mubi/mubi-hover.gif"),
            new Brand("paramount", 0xFF0064FF, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/paramount-plus/paramount-plus-cover.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/networks/4330-paramount/logos/color/4330_color_2.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/2303-paramount-plus-premium/backdrops/t2_flat_1080p.jpg", "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/paramount-plus/paramount-plus-hover.gif"),
            new Brand("peacock", 0xFFE8E8E8, "https://imkaptain.github.io/nuvio-assets/assets/images/970b675f.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/networks/3353-peacock/logos/color/3353_color_1.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/386-peacock-premium/backdrops/t2_flat_1080p.jpg", "https://64.media.tumblr.com/a378bf124ed7d00c8d7430cb8a9ae0cc/9e0da9dbc32641f6-b2/s1280x1920/e8c0ba2f6aadae5b6f532a177926528e94b04d68.gifv"),
            new Brand("pluto", 0xFFFF3EA5, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/pluto-tv/pluto-tv-cover.png", "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c3/Pluto_TV_logo_2024.svg/500px-Pluto_TV_logo_2024.svg.png", "https://raw.githubusercontent.com/ImKaptain/nuvio-assets/main/collections/providers/300-pluto-tv/backdrops/t2_flat_1080p.jpg", "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/pluto-tv/pluto-tv-hover.gif"),
            new Brand("shudder", 0xFFE01C1C, "https://imkaptain.github.io/nuvio-assets/assets/images/99e24ce1.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/companies/142877-shudder/logos/color/142877_color_1.png", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/99-shudder/backdrops/t2_flat_1080p.jpg", "https://raw.githubusercontent.com/luckynumb3rs/stremio-perfect-setup/refs/heads/main/collections/streaming/focused/shudder.gif"),
            new Brand("starz", 0xFF8BE04F, "https://imkaptain.github.io/nuvio-assets/assets/images/9e92f9b6.webp", "https://imkaptain.github.io/nuvio-assets/assets/images/262762fd.webp", "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/providers/43-starz/backdrops/t2_flat_1080p.jpg", "https://64.media.tumblr.com/81fe52878aad139bc7b4ff5db7efc766/1e7a62d9e4b13b7a-a2/s500x750/740d23b1e14a96d02282d62190ee61e2a30aed4d.gifv"),
            new Brand("tubi", 0xFF7A00F5, "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/tubi/tubi-cover.png", "https://raw.githubusercontent.com/ImKaptain/nuvio-assets/main/collections/companies/153734-tubi/logos/color/153734_color_1.png", "https://raw.githubusercontent.com/ImKaptain/nuvio-assets/main/collections/companies/153734-tubi/backdrops/t2_flat_1080p.jpg", "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/tubi/tubi-hover.gif"),
            // Studios and channels: their logo card from the same collection, or colours and name.
            new Brand("marvel", 0xFFEC1D24, 0xFF000000, P + "companies/420-marvel-studios/cards/000000/card_420_color_1.png", "MARVEL", 0xFFFFFFFF,
                    P + "companies/420-marvel-studios/logos/white/420_white_1.png", P + "companies/420-marvel-studios" + BD, null),
            new Brand("pixar", 0xFF101317, 0xFF000000, P + "companies/3-pixar/cards/000000/card_3_color_1.png", "PIXAR", 0xFFFFFFFF,
                    P + "companies/3-pixar/logos/white/3_color_1.png", P + "companies/3-pixar" + BD, null),
            new Brand("starwars", 0xFF000000, 0xFF14161C, null, "STAR\nWARS", 0xFFFFE81F, null, P + "companies/1-lucasfilm-ltd" + BD, null),
            new Brand("lucasfilm", 0xFF000000, 0xFF000000, P + "companies/1-lucasfilm-ltd/cards/000000/card_1_color_1.png", "LUCASFILM", 0xFFFFFFFF,
                    P + "companies/1-lucasfilm-ltd/logos/white/1_color_1.png", P + "companies/1-lucasfilm-ltd" + BD, null),
            new Brand("nationalgeographic", 0xFF111111, 0xFF000000, null, "National\nGeographic", 0xFFFFCE00,
                    P + "networks/43-national-geographic/logos/color/43_color_1.png", P + "networks/43-national-geographic" + BD, null),
            new Brand("natgeo", 0xFF111111, 0xFF000000, null, "Nat Geo", 0xFFFFCE00,
                    P + "networks/43-national-geographic/logos/color/43_color_1.png", P + "networks/43-national-geographic" + BD, null),
            new Brand("hbo", 0xFF2B3DF5, 0xFF08090C, "https://imkaptain.github.io/nuvio-assets/assets/images/b59babf1.webp", null, 0xFFFFFFFF,
                    P + "networks/49-hbo/logos/white/49_white.png", P + "networks/49-hbo" + BD, null),
            new Brand("jiocinema", 0xFFD9008D, 0xFF5A0B6E, null, "JioCinema", 0xFFFFFFFF, null, null, null),
            new Brand("zee5", 0xFF8230C6, 0xFF2A0F45, null, "ZEE5", 0xFFFFFFFF, null, null, null),
            new Brand("sonyliv", 0xFF0E0E0E, 0xFF2A2A2A, null, "SonyLIV", 0xFFFFFFFF, null, P + "companies/34-sony-pictures" + BD, null),
            new Brand("youtube", 0xFFFF0000, 0xFF7A0000, null, "YouTube", 0xFFFFFFFF, null, null, null),
            new Brand("aha", 0xFFFF6A00, 0xFF7A2E00, null, "aha", 0xFFFFFFFF, null, null, null),
            new Brand("sunnxt", 0xFFF7A600, 0xFF6B4300, null, "SunNXT", 0xFF111111, null, null, null),
            new Brand("mxplayer", 0xFF0E8BF1, 0xFF06345C, null, "MX Player", 0xFFFFFFFF, null, null, null),
            new Brand("viki", 0xFF1E9BF0, 0xFF0A3C66, null, "Viki", 0xFFFFFFFF, null, null, null),
    };

    private Brands() {}

    /** The logo to show for extension [name]: one you set (hold OK on its tile), else the service's. */
    public static String logoFor(android.content.Context c, String name) {
        String own = U.prefs(c).getString("logo_" + name, null);
        if (own != null && !own.isEmpty()) return own;
        Brand b = find(name);
        return b == null ? null : b.logo;
    }

    /** The wide banner for extension [name]: one you set, else the service's (null: Home picks one from its catalogue). */
    public static String bannerFor(android.content.Context c, String name) {
        String own = U.prefs(c).getString("banner_" + name, null);
        if (own != null && !own.isEmpty()) return own;
        Brand b = find(name);
        return b == null ? null : b.hero;
    }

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
