package com.jewelwise.chat;

import com.jewelwise.chat.ChatCatalogueService.ChatIntent;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class JewelleryKnowledgeService {

    public enum KnowledgeCategory {
        METALS,
        GEMSTONES,
        CARE,
        BUYING,
        TERMINOLOGY,
        HELP_CENTRE
    }

    public record KnowledgeAnswer(
            String topicId,
            KnowledgeCategory category,
            String reply,
            List<ChatResponse.QuickLink> quickLinks,
            List<String> followUpPrompts,
            String tradeoffSummary
    ) {}

    private record TopicEntry(
            String id,
            KnowledgeCategory category,
            List<String> exactPhrases,
            List<List<String>> requiredSignalGroups,
            List<String> bonusKeywords,
            String answer,
            List<ChatResponse.QuickLink> quickLinks,
            List<String> followUpPrompts,
            String tradeoffSummary
    ) {}

    private final List<TopicEntry> topics;

    public JewelleryKnowledgeService() {
        this.topics = buildTopics();
    }

    public Optional<KnowledgeAnswer> findBestAnswer(String rawMessage, ChatIntent intent) {
        if (rawMessage == null || rawMessage.isBlank()) {
            return Optional.empty();
        }
        String lower = rawMessage.toLowerCase(Locale.ROOT)
                .replaceAll("[’‘]", "'")
                .replaceAll("[“”]", "\"")
                .trim();

        TopicEntry bestTopic = null;
        int bestScore = 0;

        for (TopicEntry topic : topics) {
            int score = scoreTopic(topic, lower, intent);
            if (score > bestScore) {
                bestScore = score;
                bestTopic = topic;
            }
        }

        if (bestTopic == null || bestScore < 10) {
            return Optional.empty();
        }

        return Optional.of(new KnowledgeAnswer(
                bestTopic.id(),
                bestTopic.category(),
                bestTopic.answer(),
                bestTopic.quickLinks(),
                bestTopic.followUpPrompts(),
                bestTopic.tradeoffSummary()
        ));
    }

    public ChatResponse buildClarificationResponse(String rawMessage, ChatIntent intent, String safeNotice) {
        String reply = switch (intent) {
            case JEWELLERY_CARE ->
                    "I can share exact care and cleaning steps, though I want to give advice safe for your specific material. "
                            + "Could you let me know whether your piece is **925 sterling silver**, **solid gold**, **gold-plated**, **950 platinum**, **diamond**, **emerald**, or **pearl**?";
            case BUYING_ADVICE ->
                    "I would love to tailor buying advice for you! Could you tell me who the piece is for, the main occasion (daily wear, office, wedding/festive, or engagement), and roughly what INR budget range you have in mind?";
            case JEWELWISE_HELP ->
                    "I am JewelWise's Help Centre assistant! Are you looking for help with **getting recommendations** (`recommend.html`), **weighted match scoring (30/25/20/15/10)**, **Shop filters** (`shop.html`), **comparing items**, or **cart & delivery rules**?";
            default ->
                    "I want to give you an accurate answer rather than guessing. Could you clarify whether you are asking about **precious metals & purity** (Gold karats, Silver, Platinum, Hallmarking), **gemstones & 4Cs**, **jewellery care**, **buying guidance**, or **how to use JewelWise**?";
        };

        List<ChatResponse.QuickLink> links = intent == ChatIntent.JEWELWISE_HELP
                ? List.of(
                        new ChatResponse.QuickLink("Find Jewellery", "recommend.html"),
                        new ChatResponse.QuickLink("Browse Shop", "shop.html"),
                        new ChatResponse.QuickLink("About JewelWise", "about.html")
                )
                : List.of(
                        new ChatResponse.QuickLink("Browse Catalogue", "shop.html"),
                        new ChatResponse.QuickLink("Open Preference Finder", "recommend.html")
                );

        List<String> followUps = switch (intent) {
            case JEWELLERY_CARE -> List.of(
                    "How do I clean sterling silver?",
                    "How do I clean my diamond ring?",
                    "How do I care for pearls?"
            );
            case JEWELWISE_HELP -> List.of(
                    "How do I get recommendations on JewelWise?",
                    "How does JewelWise calculate recommendation scores?",
                    "How do I use Shop filters?"
            );
            default -> List.of(
                    "Why is platinum costlier than silver?",
                    "What are the 4Cs of diamonds?",
                    "How do I get recommendations on JewelWise?"
            );
        };

        return new ChatResponse(
                reply,
                List.of(),
                links,
                "fallback",
                "catalogue-fallback",
                List.of(),
                null,
                followUps,
                safeNotice
        );
    }

    private int scoreTopic(TopicEntry topic, String lower, ChatIntent intent) {
        int score = 0;

        for (String phrase : topic.exactPhrases()) {
            if (containsPhrase(lower, phrase)) {
                score += 14 + Math.min(8, phrase.length() / 5);
            }
        }

        if (!topic.requiredSignalGroups().isEmpty()) {
            boolean allGroupsMatched = true;
            int groupScore = 0;
            for (List<String> group : topic.requiredSignalGroups()) {
                boolean matchedGroup = false;
                for (String token : group) {
                    if (containsPhrase(lower, token)) {
                        matchedGroup = true;
                        groupScore += 7;
                        break;
                    }
                }
                if (!matchedGroup) {
                    allGroupsMatched = false;
                    break;
                }
            }
            if (allGroupsMatched) {
                score += groupScore;
            }
        }

        int bonusHits = 0;
        for (String kw : topic.bonusKeywords()) {
            if (containsPhrase(lower, kw)) {
                bonusHits++;
            }
        }
        score += Math.min(bonusHits, 4) * 2;

        if (score > 0 && matchesIntentDomain(topic.category(), intent)) {
            score += 4;
        }

        return score;
    }

    private boolean matchesIntentDomain(KnowledgeCategory category, ChatIntent intent) {
        return switch (intent) {
            case JEWELLERY_CARE -> category == KnowledgeCategory.CARE;
            case BUYING_ADVICE -> category == KnowledgeCategory.BUYING;
            case JEWELWISE_HELP -> category == KnowledgeCategory.HELP_CENTRE;
            case JEWELLERY_KNOWLEDGE -> category == KnowledgeCategory.METALS
                    || category == KnowledgeCategory.GEMSTONES
                    || category == KnowledgeCategory.TERMINOLOGY;
            default -> false;
        };
    }

    private boolean containsPhrase(String text, String phrase) {
        if (phrase == null || phrase.isBlank()) return false;
        return Pattern.compile("\\b" + Pattern.quote(phrase.toLowerCase(Locale.ROOT)) + "\\b")
                .matcher(text)
                .find();
    }

    private List<TopicEntry> buildTopics() {
        List<TopicEntry> list = new ArrayList<>();

        // =========================================================
        // PART 1.1 — PRECIOUS METALS KNOWLEDGE
        // =========================================================

        list.add(new TopicEntry(
                "platinum_vs_silver_cost",
                KnowledgeCategory.METALS,
                List.of(
                        "why is platinum costlier than silver",
                        "why platinum is more expensive than silver",
                        "why is platinum expensive compared to silver",
                        "why does platinum cost more than silver",
                        "platinum costlier than silver",
                        "platinum pricier than silver"
                ),
                List.of(
                        List.of("platinum"),
                        List.of("silver"),
                        List.of("why", "costlier", "more expensive", "pricier", "cost more", "expensive")
                ),
                List.of("rarity", "extraction", "refining", "demand", "density", "durability", "price"),
                """
                        **Why Platinum Is Significantly Costlier Than Silver:**

                        • **Geological Rarity:** Platinum is a rare platinum-group metal mined in very few locations globally (roughly 30 times rarer than gold and vastly scarcer than silver). Silver is far more abundant and often recovered as a byproduct of copper, lead, and zinc mining.
                        • **Extraction & Complex Refining:** Platinum ore yields only tiny amounts of metal per tonne of rock and takes months of multi-stage chemical separation. Its melting point (~1,768°C) is nearly double silver's (~962°C), demanding specialized casting equipment and skilled master bench labour.
                        • **Industrial & Market Demand:** Beyond fine jewellery, platinum is heavily consumed in automotive catalytic converters, electronics, chemical catalysts, and medical devices—creating sustained raw-material competition.
                        • **Higher Density & Purity:** Fine platinum is typically **950 Platinum (95% pure)** and roughly twice as dense as **925 Sterling Silver (92.5% pure)** (~21.45 g/cm³ vs. ~10.49 g/cm³). An identical ring silhouette requires nearly twice the metal weight in platinum.
                        • **Durability & Zero Tarnishing:** Platinum naturally resists tarnish, stays cool-white without rhodium plating, and displaces rather than wears away under scratches—protecting gemstone prongs long term—whereas softer 925 silver needs anti-tarnish care.
                        • **Resulting Price Gap:** Combined scarcity, refining complexity, higher purity, and double metal weight place solid 950 platinum in an heirloom luxury tier while sterling silver remains accessible for everyday styling. *(Note: JewelWise's catalogue distinguishes solid 950 platinum from more affordable platinum-clad/bonded 925 silver designs.)*""",
                List.of(
                        new ChatResponse.QuickLink("Browse Platinum", "shop.html?q=Platinum"),
                        new ChatResponse.QuickLink("Browse Silver", "shop.html?q=Silver")
                ),
                List.of(
                        "Compare silver and platinum jewellery",
                        "Is white gold the same as platinum?",
                        "Why does silver tarnish?"
                ),
                null
        ));

        list.add(new TopicEntry(
                "white_gold_vs_platinum",
                KnowledgeCategory.METALS,
                List.of(
                        "is white gold the same as platinum",
                        "white gold vs platinum",
                        "white gold and platinum",
                        "difference between white gold and platinum"
                ),
                List.of(
                        List.of("white gold"),
                        List.of("platinum")
                ),
                List.of("same", "rhodium", "alloy", "palladium", "nickel", "hypoallergenic"),
                """
                        **No — White Gold and Platinum Are Different Metals:**

                        • **Metal Composition:** Pure gold is always warm yellow. **White gold** (typically 18K = 75% gold or 14K = 58.3% gold) is made by alloying yellow gold with white metals such as **palladium**, silver, or nickel, then coated with bright **rhodium plating** for an icy finish. **Platinum** (usually **950 Platinum**, 95% pure platinum) is naturally cool grey-white throughout.
                        • **Colour Maintenance:** Over years of wear, white gold's thin rhodium layer gradually wears down, revealing a faint warm undertone until it is re-plated. Platinum never needs rhodium re-plating to stay white.
                        • **Weight & Feel:** Platinum is roughly 40–60% denser than 18K/14K white gold, giving rings and bands a noticeably heavier, substantial feel on the finger.
                        • **Durability & Metal Wear:** White gold is slightly harder against early surface nicks, whereas platinum scratches into a soft patina by shifting metal slightly rather than wearing away—making platinum prongs extra durable over decades.
                        • **Skin Sensitivity:** 950 platinum is naturally **hypoallergenic**. Nickel-alloyed white gold can irritate sensitive skin (palladium-alloyed white gold is safer).""",
                List.of(
                        new ChatResponse.QuickLink("Browse Platinum", "shop.html?q=Platinum"),
                        new ChatResponse.QuickLink("Browse Gold", "shop.html?q=Gold")
                ),
                List.of(
                        "What is the difference between 18K and 22K gold?",
                        "Why is platinum costlier than silver?",
                        "Compare gold and platinum jewellery"
                ),
                null
        ));

        list.add(new TopicEntry(
                "gold_karats_purity",
                KnowledgeCategory.METALS,
                List.of(
                        "difference between 18k and 22k gold",
                        "18k vs 22k gold",
                        "18k and 22k",
                        "how much gold is in 18k jewellery",
                        "how much gold is in 18k",
                        "how much gold is in 22k",
                        "what does 18k mean",
                        "what does 22k mean",
                        "what is 24k gold",
                        "gold purity karats",
                        "14k vs 18k"
                ),
                List.of(
                        List.of("18k", "22k", "24k", "14k", "karat", "karats", "750", "916")
                ),
                List.of("gold", "alloy", "percentage", "purity", "hallmark", "soft", "durable"),
                """
                        **Gold Karats & Purity Breakdown (Out of 24 Parts):**

                        • **24K Gold (99.9% / 999):** Virtually pure gold. Rich bright yellow, very soft and easily bent—suited to coins and bullion rather than everyday prongs or clasps.
                        • **22K Gold (91.6% / 916 Hallmark):** Contains **91.6% pure gold** and **8.4% strengthening alloys** (copper/silver/zinc). Classic deep warm gold prized for traditional Indian bridal, festive, and heritage pieces, though still relatively malleable under sharp knocks.
                        • **18K Gold (75.0% / 750 Hallmark):** Contains **75% pure gold** (18 of 24 parts) and **25% alloy metals**. Balances rich precious-metal value with noticeably higher hardness—the global standard for diamond engagement rings, fine gemstone settings, and rose/white gold alloys.
                        • **14K Gold (58.3% / 585 Hallmark):** Contains **58.3% pure gold** and **41.7% alloys**. Harder, more scratch-resistant, lighter in warm tone, and more budget-friendly for active daily wear.

                        **Choosing Between 18K and 22K:** Pick **22K** for traditional yellow lustre and plain heritage silhouettes; pick **18K** when you want daily-wear strength, crisp stone prongs, or subtle rose/white tones.""",
                List.of(
                        new ChatResponse.QuickLink("Browse Gold Jewellery", "shop.html?q=Gold"),
                        new ChatResponse.QuickLink("Find Jewellery", "recommend.html")
                ),
                List.of(
                        "What is hallmarking in jewellery?",
                        "Is white gold the same as platinum?",
                        "Compare solid gold and gold-plated jewellery"
                ),
                null
        ));

        list.add(new TopicEntry(
                "gold_silver_hallmarking",
                KnowledgeCategory.METALS,
                List.of(
                        "what is hallmarking",
                        "what is a hallmark",
                        "bis hallmark",
                        "huid",
                        "what does 925 mean",
                        "what does 916 mean",
                        "what does 750 mean",
                        "what does 950 mean",
                        "925 silver purity",
                        "is 925 silver hallmarked"
                ),
                List.of(
                        List.of("hallmark", "hallmarked", "hallmarks", "hallmarking", "bis", "huid", "916", "750", "925", "950")
                ),
                List.of("purity", "stamp", "fineness", "certified", "authentic", "gold", "silver", "platinum"),
                """
                        **Hallmarking & Jewellery Fineness Stamps:**

                        • **What Hallmarking Does:** A hallmark is an official assay stamp certifying that a precious-metal piece actually meets its claimed purity rather than relying on visual appearance alone.
                        • **Common Fineness Numbers (Parts per 1,000):**
                          - **999 / 916 / 750 / 585 (Gold):** 24K (99.9%), 22K (91.6%), 18K (75.0%), and 14K (58.3%) solid gold.
                          - **925 (Sterling Silver):** 92.5% pure silver + 7.5% alloy (typically copper) for durable structure.
                          - **950 (Platinum):** 95.0% pure platinum.
                        • **BIS Hallmarking & HUID (India):** Genuine BIS-hallmarked gold jewellery carries the BIS standard logo, purity/fineness code (e.g., `22K916` or `18K750`), and a unique 6-character alphanumeric **HUID** traceability code.
                        • **Plating Caution:** Stamps like `GP`, `GEP`, `18KGP`, or `Platinum-Clad 925` indicate a thin surface layer over brass or silver—not solid precious metal throughout.""",
                List.of(
                        new ChatResponse.QuickLink("Browse Shop", "shop.html")
                ),
                List.of(
                        "What is the difference between 18K and 22K gold?",
                        "Compare solid gold and gold-plated jewellery",
                        "How much gold is in 18K jewellery?"
                ),
                null
        ));

        list.add(new TopicEntry(
                "silver_tarnish_science",
                KnowledgeCategory.METALS,
                List.of(
                        "why does silver tarnish",
                        "can silver jewellery turn black",
                        "why does silver turn black",
                        "silver turning black",
                        "why silver tarnishes",
                        "does 925 silver tarnish"
                ),
                List.of(
                        List.of("silver", "sterling"),
                        List.of("tarnish", "tarnishes", "tarnishing", "black", "darken", "oxidise", "oxidize")
                ),
                List.of("925", "sulfur", "moisture", "humidity", "air", "prevent", "clean"),
                """
                        **Why Silver Tarnishes & Turns Dark or Black:**

                        • **Chemical Reaction (Not Rust):** Yes, real **925 sterling silver** can darken to yellow, brown, or black over time. Silver reacts with tiny traces of **hydrogen sulfide** and sulfur compounds in the air to form a thin surface layer of dark **silver sulfide ($Ag_2S$)**.
                        • **Why 925 Sterling Silver Tarnishes Faster Than Fine Silver:** Sterling silver contains **92.5% pure silver + 7.5% copper** for strength; copper accelerates oxidation when exposed to humidity, skin oils, sweat acidity, perfumes, hairspray, or chlorinated pool water.
                        • **Not a Sign of Fake Silver:** Turning dark actually confirms reactive silver/copper content rather than stainless steel or cheap rhodium-coated alloy.
                        • **Reversible & Preventable:** Tarnish stays strictly on the surface and comes off easily with a silver polishing cloth or mild lukewarm soapy wash. (Note: **Oxidised silver** uses controlled darkening intentionally for artisan contrast—avoid polishing recessed antiqued shadows away.)""",
                List.of(
                        new ChatResponse.QuickLink("Browse Silver Jewellery", "shop.html?q=Silver")
                ),
                List.of(
                        "How do I clean sterling silver?",
                        "Why is platinum costlier than silver?",
                        "Compare silver and platinum jewellery"
                ),
                null
        ));

        list.add(new TopicEntry(
                "plating_vermeil_palladium",
                KnowledgeCategory.METALS,
                List.of(
                        "what is gold vermeil",
                        "gold plated vs vermeil",
                        "what is palladium",
                        "what is platinum clad",
                        "what is rhodium plating",
                        "gold plating wear off"
                ),
                List.of(
                        List.of("vermeil", "palladium", "clad", "bonded", "rhodium", "electroplated", "gold-plated", "plating")
                ),
                List.of("base metal", "brass", "micron", "solid", "silver", "wear", "durability"),
                """
                        **Plating, Vermeil, Clad Metals & Palladium Explained:**

                        • **Gold-Plated (Flash / Electroplated):** A microscopic gold layer applied over a base metal such as brass or copper alloy. Affordable for trend silhouettes, though frequent friction, sweat, and perfume gradually wear the layer down.
                        • **Gold Vermeil:** Specifically pairs a genuine **925 sterling silver** base with a thicker electroplated gold layer (commonly 2.5 microns+), giving better value and skin compatibility than brass-core plating.
                        • **Platinum-Clad / Platinum-Bonded 925 Silver:** Bonds a real platinum outer shell onto a sterling silver core—delivering platinum's cool-white tarnish resistance at mid-tier pricing, without the heavy density of solid 950 platinum.
                        • **Rhodium Plating:** An ultra-bright, hard platinum-group finish applied over white gold (or silver) for mirror shine; it wears slowly over years and can be re-plated by a jeweller.
                        • **Palladium:** A sister metal in the platinum family—naturally white, lighter than platinum, tarnish-resistant, and widely used to alloy nickel-free white gold.""",
                List.of(
                        new ChatResponse.QuickLink("Browse Catalogue", "shop.html")
                ),
                List.of(
                        "Compare solid gold and gold-plated jewellery",
                        "Is white gold the same as platinum?",
                        "How do I care for plated jewellery?"
                ),
                null
        ));

        // =========================================================
        // PART 1.2 — GEMSTONES KNOWLEDGE
        // =========================================================

        list.add(new TopicEntry(
                "diamond_4cs",
                KnowledgeCategory.GEMSTONES,
                List.of(
                        "what are the 4cs of diamonds",
                        "4cs of diamonds",
                        "4 cs of diamonds",
                        "four cs of diamonds",
                        "diamond clarity color cut carat",
                        "diamond grading"
                ),
                List.of(
                        List.of("4cs", "4 cs", "four cs", "cut", "clarity", "carat", "color", "colour"),
                        List.of("diamond", "diamonds", "gemstone")
                ),
                List.of("grading", "gia", "igi", "brilliance", "flawless", "inclusions"),
                """
                        **The 4Cs of Diamonds (Universal Quality Framework):**

                        • **1. Cut (Sparkle & Light Return):** Measures how accurately the facets are proportioned, angled, and polished (e.g., Excellent/Ideal to Poor). **Cut** has the single biggest impact on brilliance and fire—even a high-colour stone looks dull if cut too deep or too shallow.
                        • **2. Colour (D to Z Scale):** Grades absence of body tint from **D** (rare icy colourless) to **Z** (light yellow/brown). **D–F** are colourless; **G–J** are near-colourless and offer strong visual value, especially in warm yellow/rose gold.
                        • **3. Clarity (Inclusions & Blemishes):** Graded **FL / IF** (Flawless), **VVS1–VVS2**, **VS1–VS2**, **SI1–SI2**, and **I1–I3**. Most **VS1–VS2** (and well-selected **SI1**) diamonds look completely clean to the naked eye ("eye-clean") at a friendlier price than Flawless.
                        • **4. Carat (Weight, Not Just Diameter):** **1 carat = 0.20 grams (100 points)**. Larger carat prices rise steeply because large rough crystals are scarcer; always judge face-up millimeter spread alongside carat weight.""",
                List.of(
                        new ChatResponse.QuickLink("Browse Diamond / Stone Pieces", "shop.html?q=Diamond"),
                        new ChatResponse.QuickLink("Open Preference Finder", "recommend.html")
                ),
                List.of(
                        "Are lab-grown diamonds real diamonds?",
                        "How do I clean my diamond ring?",
                        "What is moissanite vs diamond?"
                ),
                null
        ));

        list.add(new TopicEntry(
                "lab_grown_vs_natural_diamonds",
                KnowledgeCategory.GEMSTONES,
                List.of(
                        "are lab-grown diamonds real diamonds",
                        "are lab grown diamonds real",
                        "lab-grown vs natural diamonds",
                        "lab created diamonds",
                        "hpht and cvd diamonds"
                ),
                List.of(
                        List.of("lab-grown", "lab grown", "lab-created", "lab created", "synthetic diamond", "hpht", "cvd"),
                        List.of("diamond", "diamonds", "real")
                ),
                List.of("natural", "mined", "carbon", "mohs", "igi", "gia", "price"),
                """
                        **Yes — Lab-Grown Diamonds Are Real Diamonds:**

                        • **Identical Crystal & Physics:** Grown via **HPHT** (High-Pressure High-Temperature) or **CVD** (Chemical Vapour Deposition), lab-grown diamonds consist of pure crystallized carbon in the exact same atomic lattice as mined diamonds—with identical **Mohs 10 hardness**, refractive index, thermal conductivity, and sparkle.
                        • **Not a Simulant:** Unlike cubic zirconia (CZ) or moissanite (silicon carbide), a lab-grown diamond is chemically a diamond and is graded by **GIA / IGI** on the same **4Cs** scale.
                        • **Key Differences (Origin & Value):**
                          - **Natural Diamonds:** Formed geologically over billions of years, rarer as large high-grade stones, traditionally priced higher with stronger heirloom scarcity perception.
                          - **Lab-Grown Diamonds:** Offer larger carat sizes or higher colour/clarity grades within the same budget, typically at noticeably lower retail prices, though long-term secondary resale premiums are lower as production scales.
                        • **Buying Tip:** Look for an independent grading report (GIA/IGI) whichever origin you prefer.""",
                List.of(
                        new ChatResponse.QuickLink("Browse Diamond / Stone Pieces", "shop.html?q=Diamond")
                ),
                List.of(
                        "What are the 4Cs of diamonds?",
                        "What is moissanite vs diamond?",
                        "How do I clean my diamond ring?"
                ),
                null
        ));

        list.add(new TopicEntry(
                "gemstones_hardness_moissanite_coloured",
                KnowledgeCategory.GEMSTONES,
                List.of(
                        "what is moissanite",
                        "moissanite vs diamond",
                        "gemstone hardness",
                        "mohs scale",
                        "sapphire vs ruby",
                        "are emeralds durable",
                        "emerald care",
                        "precious gemstones"
                ),
                List.of(
                        List.of("moissanite", "sapphire", "ruby", "rubies", "emerald", "emeralds", "mohs", "gemstone hardness", "gemstones")
                ),
                List.of("hardness", "durable", "daily wear", "brilliance", "fire", "pearl", "zircon"),
                """
                        **Gemstones, Mohs Hardness & Everyday Durability:**

                        • **Mohs Scale of Scratch Resistance (1–10):**
                          - **Diamond (10):** Hardest natural stone; resists everyday surface scratching, though sharp blows on exposed edges can still chip.
                          - **Moissanite (9.25):** Lab-created silicon carbide; nearly as hard as diamond, lower cost, and produces noticeably higher rainbow "fire" (double refraction) under bright light.
                          - **Ruby & Sapphire — Corundum (9):** Exceptionally durable for daily-wear rings and pendants (red = ruby, blue/pink/yellow/white = sapphire).
                          - **Emerald — Beryl (7.5–8):** Prized for lush green saturation, yet often contains natural internal fissures ("jardin") traditionally oiled—best in protective bezel/halo settings and kept out of ultrasonic cleaners.
                          - **Freshwater Pearl (2.5–4.5):** Organic gem with soft lustre; scratches easily and reacts with acids/perfumes—best worn on necklaces/earrings and wiped clean after wear.
                        • **Daily Ring Tip:** Prioritize **Mohs 9–10** stones (diamonds, moissanite, sapphires, rubies) for daily rings; save emeralds, opals, and pearls for gentler wear.""",
                List.of(
                        new ChatResponse.QuickLink("Browse Stone & Pearl Pieces", "shop.html?q=Pearl")
                ),
                List.of(
                        "What are the 4Cs of diamonds?",
                        "How do I clean my diamond ring?",
                        "How do I care for pearl jewellery?"
                ),
                null
        ));

        // =========================================================
        // PART 1.4 — JEWELLERY CARE & MAINTENANCE
        // =========================================================

        list.add(new TopicEntry(
                "clean_diamond_ring",
                KnowledgeCategory.CARE,
                List.of(
                        "how do i clean my diamond ring",
                        "clean my diamond ring",
                        "clean a diamond ring",
                        "clean diamond jewellery",
                        "how to clean diamonds"
                ),
                List.of(
                        List.of("clean", "wash", "care", "shine", "soak"),
                        List.of("diamond", "diamonds", "sapphire", "ruby", "ring")
                ),
                List.of("soap", "brush", "warm water", "prongs", "ultrasonic", "cloth"),
                """
                        **How to Safely Clean a Diamond Ring at Home:**

                        • **1. Mild Soapy Soak:** Mix a small bowl of **lukewarm water** with a few drops of gentle liquid dish soap (no bleach, chlorine, ammonia, or harsh degreasers). Soak the ring for **15–20 minutes** to loosen skin oils and lotion behind the stone.
                        • **2. Gentle Brushing:** Use a clean, **soft-bristled baby toothbrush** to lightly brush around the pavilion (underside of the diamond), gallery, and prongs where grime dulls sparkle.
                        • **3. Safe Rinse & Dry:** Place a strainer or plug in the sink, rinse thoroughly in lukewarm water, and pat dry with a **lint-free microfiber cloth** (avoid paper towels, which can snag prongs or scratch soft gold/platinum).
                        • **Important Cautions:**
                          - Inspect prongs first—if a stone rattles or feels loose, skip brushing and ultrasonic cleaners and take it to a jeweller.
                          - Avoid chlorine/bleach (which weakens gold alloys) and skip ultrasonic cleaners if your ring also has **emeralds, opals, pearls, or fracture-filled stones**.""",
                List.of(),
                List.of(
                        "How do I clean sterling silver?",
                        "What are the 4Cs of diamonds?",
                        "How do I care for pearls?"
                ),
                null
        ));

        list.add(new TopicEntry(
                "clean_sterling_silver",
                KnowledgeCategory.CARE,
                List.of(
                        "how do i clean sterling silver",
                        "clean sterling silver",
                        "how to clean silver jewellery",
                        "remove tarnish from silver",
                        "prevent silver from tarnishing"
                ),
                List.of(
                        List.of("clean", "polish", "remove tarnish", "maintain", "care", "store", "storage", "wash"),
                        List.of("silver", "sterling")
                ),
                List.of("tarnish", "cloth", "pouch", "oxidised", "anti-tarnish"),
                """
                        **How to Clean & Store 925 Sterling Silver:**

                        • **Routine Buffing (Light Tarnish):** Gently wipe with a dedicated **microfiber silver polishing cloth**—avoid abrasive paper towels or gritty pastes that leave micro-scratches.
                        • **Mild Wash (Oils & Residue):** Swish briefly in **lukewarm water with mild dish soap**, rinse in clean water, and **dry immediately and completely** with a soft cloth before storing.
                        • **What to Avoid:**
                          - Never soak **oxidised silver**, **pearls**, **porously set gems**, or **gold-plated silver** in chemical silver dips or baking-soda/foil baths—chemical dips strip intentional antiqued dark details and etch delicate stones.
                          - Keep silver away from swimming pool chlorine, sulphur hot springs, perfumes, and humid bathrooms.
                        • **Best Storage:** Store each piece flat and separated in a dry, **airtight zip pouch** (ideally with an anti-tarnish strip or silica packet).""",
                List.of(),
                List.of(
                        "Why does silver tarnish?",
                        "How do I clean my diamond ring?",
                        "How do I care for gold-plated jewellery?"
                ),
                null
        ));

        list.add(new TopicEntry(
                "pearl_plated_general_care",
                KnowledgeCategory.CARE,
                List.of(
                        "how do i care for pearl",
                        "how to clean pearls",
                        "how to care for gold plated",
                        "gold-plated care",
                        "how should i store jewellery",
                        "jewellery care tips",
                        "care for heirloom jewellery"
                ),
                List.of(
                        List.of("care", "clean", "store", "storage", "maintain", "maintenance", "protect"),
                        List.of("pearl", "pearls", "plated", "gold-plated", "emerald", "heirloom", "jewellery", "jewelry")
                ),
                List.of("perfume", "water", "sweat", "cloth", "pouch"),
                """
                        **Essential Jewellery Care & Storage Guide:**

                        • **The "Last On, First Off" Rule:** Apply perfume, hairspray, sunscreen, and lotions first and let them dry completely before putting on jewellery—especially **pearls**, **emeralds**, and **gold-plated** pieces.
                        • **Pearl Care:** Wipe pearls after wear with a soft dry (or lightly water-dampened) cloth to remove skin oils. Never soak pearls, never use soap/detergents or ultrasonic cleaners, and store silk-strung necklaces **flat** in a breathable soft pouch so they do not dry out or get scratched.
                        • **Gold-Plated & Vermeil Care:** Keep dry—remove before bathing, swimming, or workouts, never use abrasive metal polish (which rubs away the thin plating), and wipe gently with a clean microfiber cloth.
                        • **Separate Storage:** Store diamonds separately from softer gold, silver, and pearls so hard stones cannot scratch adjacent metals.""",
                List.of(),
                List.of(
                        "How do I clean sterling silver?",
                        "How do I clean my diamond ring?",
                        "Why does silver tarnish?"
                ),
                null
        ));

        // =========================================================
        // PART 1.3 — JEWELLERY BUYING ADVICE
        // =========================================================

        list.add(new TopicEntry(
                "buying_budget_everyday_occasions",
                KnowledgeCategory.BUYING,
                List.of(
                        "how to choose jewellery",
                        "jewellery buying guide",
                        "budget planning for jewellery",
                        "what should i consider when buying jewellery",
                        "buying engagement ring",
                        "wedding jewellery buying",
                        "everyday jewellery tips",
                        "how to plan a jewellery budget"
                ),
                List.of(
                        List.of("buying", "buy", "budget", "plan", "consider", "choose", "selection", "guide", "tips"),
                        List.of("engagement", "wedding", "everyday", "daily wear", "gifting", "gift", "occasion", "jewellery", "jewelry", "ring")
                ),
                List.of("comfort", "prong", "metal", "value", "size", "neckline"),
                """
                        **Practical Jewellery Buying & Budget Planning Advice:**

                        • **1. Match Metal to Wear Frequency:**
                          - **Daily Rings, Bands & Chains:** Invest more of your budget into **solid 14K/18K gold**, **950 platinum**, or **925 sterling silver** since hands and clasps face constant friction, water, and soap.
                          - **Occasional / Statement & Festive Styles:** Consider **gold-plated** or **platinum-clad/bonded 925 silver** to achieve sculptural bridal/party looks without over-stretching budget.
                        • **2. Comfort & Setting Security:** For everyday/office wear, prefer **low-profile prongs** or **bezel settings** that do not snag knitwear, and sturdy clasps (lobster or box with safety latch) on chains/bracelets.
                        • **3. Engagement & Diamond Value Tips:** Prioritize **Cut** first for visible sparkle, aim for **G–I colour** and **VS2–SI1 eye-clean clarity** to maximize visual size per rupee, and verify independent grading + hallmarking (`750` / `950`).
                        • **4. Outfit & Neckline Balance:** Pair chokers/collars with open or ethnic necklines, delicate pendants with V-necks or office shirts, and keep either earrings or necklace as the focal point.""",
                List.of(
                        new ChatResponse.QuickLink("Open Preference Finder", "recommend.html"),
                        new ChatResponse.QuickLink("Browse Catalogue", "shop.html")
                ),
                List.of(
                        "How do I get recommendations on JewelWise?",
                        "What are the 4Cs of diamonds?",
                        "Compare solid gold and gold-plated jewellery"
                ),
                null
        ));

        // =========================================================
        // PART 1.5 — JEWELLERY TERMINOLOGY
        // =========================================================

        list.add(new TopicEntry(
                "terminology_settings_finishes_styles",
                KnowledgeCategory.TERMINOLOGY,
                List.of(
                        "what is a bezel setting",
                        "what is a prong setting",
                        "what is pave",
                        "what is pavé",
                        "what is a solitaire",
                        "what is halo setting",
                        "what is a choker",
                        "what is a jhumka",
                        "what is a tennis bracelet",
                        "jewellery terminology",
                        "jewellery settings",
                        "jewellery finishes",
                        "necklace types"
                ),
                List.of(
                        List.of("setting", "settings", "bezel", "prong", "pave", "pavé", "halo", "channel", "solitaire",
                                "choker", "jhumka", "tennis bracelet", "filigree", "kundan", "meenkari", "terminology", "finish", "finishes")
                ),
                List.of("necklace", "earring", "ring", "bracelet", "style", "matte", "brushed", "oxidised"),
                """
                        **Key Jewellery Terminology (Settings, Finishes & Silhouettes):**

                        • **Stone Settings:**
                          - **Solitaire / Prong:** Uses 4 or 6 metal claws to lift a single focal stone so maximum light enters.
                          - **Bezel:** Wraps a smooth metal rim around the gem edge—sleek, snag-free, and protective for active daily wear or softer stones.
                          - **Pavé / Micro-Pavé:** Sets tiny closely spaced accent stones across the band surface like cobblestones for continuous shimmer.
                          - **Halo:** Surrounds a centre gem with a ring of small accent stones to boost overall sparkle and visual spread.
                        • **Surface Finishes:** **High Polish** (mirror shine), **Matte / Satin / Brushed** (soft diffused sheen hiding hairline scuffs), **Hammered** (hand-textured facets), **Oxidised** (artistically darkened crevices on 925 silver), and **Filigree / Kundan** (delicate metalwork or foil-backed traditional stone setting).
                        • **Classic Silhouettes:** **Necklaces** (tight Choker, collarbone Princess, drop Pendant, link Chain); **Earrings** (Studs, Hoops, Drops, traditional bell Jhumkas); **Wristwear** (open Cuff, rigid Bangle, flexible Tennis/Link Bracelet); **Handwear** (Rings with focal stones vs. Bands with uniform profiles).""",
                List.of(
                        new ChatResponse.QuickLink("Explore All 7 Categories", "shop.html")
                ),
                List.of(
                        "Compare rings and bands",
                        "What are the 4Cs of diamonds?",
                        "How do I use Shop filters?"
                ),
                null
        ));

        // =========================================================
        // PART 3 — INTEGRATED JEWELWISE HELP CENTRE
        // =========================================================

        list.add(new TopicEntry(
                "help_what_jewelwise_does",
                KnowledgeCategory.HELP_CENTRE,
                List.of(
                        "what does jewelwise do",
                        "about jewelwise",
                        "what is jewelwise",
                        "what features does jewelwise have",
                        "existing application features",
                        "how to use jewelwise"
                ),
                List.of(
                        List.of("jewelwise"),
                        List.of("what does", "what is", "features", "capabilities", "about", "overview", "use", "application")
                ),
                List.of("catalogue", "shop", "recommend", "cart", "checkout", "chatbot"),
                """
                        **What JewelWise Offers (Verified Platform Features):**

                        • **Curated 70-Piece Catalogue (`shop.html`):** Browse 70 structured pieces across **7 categories** (10 each in Rings, Bands, Necklaces, Earrings, Bracelets, Chains, and Pendants) priced from **₹499 to ₹40,361** *(illustrative academic catalogue records)*.
                        • **Multi-Criteria Preference Finder (`recommend.html`):** Ranks all 70 items transparently using weighted scoring across Budget, Category, Material, Outfit, and Usage Type—showing Exact, Close, and Alternative matches with full trade-offs.
                        • **Product Details Modal:** Click any product card or **View Details / Quick View** to inspect material integrity notes, finish, outfits, usage types, illustrative specs, and add 1–10 items to cart.
                        • **Persistent Cart & Simulated Checkout (`cart.html` -> `checkout.html` -> `success.html`):** Backed by Spring Boot + MySQL (`/api/cart`, `/api/orders`) with free insured delivery at **₹2,000+** (**₹99** below ₹2,000) and simulated **UPI, Card, NetBanking, or Cash on Delivery** checkout.
                        • **JewelWise AI Assistant:** Answers catalogue searches, metal/product comparisons, general jewellery education, care guides, and application Help Centre questions.""",
                List.of(
                        new ChatResponse.QuickLink("Browse Shop", "shop.html"),
                        new ChatResponse.QuickLink("Find Jewellery", "recommend.html"),
                        new ChatResponse.QuickLink("About JewelWise", "about.html")
                ),
                List.of(
                        "How do I get recommendations on JewelWise?",
                        "How does JewelWise calculate recommendation scores?",
                        "How do I use Shop filters?"
                ),
                null
        ));

        list.add(new TopicEntry(
                "help_get_recommendations",
                KnowledgeCategory.HELP_CENTRE,
                List.of(
                        "how do i get recommendations",
                        "how to get recommendations",
                        "get recommendations on jewelwise",
                        "how to use recommendation finder",
                        "how to use find jewellery",
                        "how to get better recommendations",
                        "improve my recommendations"
                ),
                List.of(
                        List.of("recommend", "recommendations", "preference finder", "find jewellery"),
                        List.of("how do i", "how to", "get", "better", "improve", "use")
                ),
                List.of("budget", "category", "material", "outfit", "type", "reset"),
                """
                        **How to Get (and Improve) Recommendations on JewelWise:**

                        • **Step 1 — Open Find Jewellery (`recommend.html`):** You can combine up to **5 optional criteria**:
                          1. **Maximum Budget in INR** *(leave blank for any budget)*
                          2. **Jewellery Category** *(Rings, Bands, Necklaces, Earrings, Bracelets, Chains, Pendants, or Any)*
                          3. **Material** *(Gold, Silver, Platinum, Pearl, Diamond / Stones, or Any)*
                          4. **Outfit** *(Casual, Ethnic Wear, Party Wear Western, or Any)*
                          5. **Type** *(Daily Wear, Professional / Work, Traditional / Festive, Partywear, or Any)*
                        • **Step 2 — Submit:** Click **Find My Perfect Match** to score and rank all 70 catalogue pieces immediately, or click **Reset to Any** to clear every field.
                        • **Tips for Better Recommendations:**
                          - **Leave non-priority fields on "Any":** Only active criteria count toward your score, so keeping secondary fields flexible avoids diluting what matters most.
                          - **Give a realistic INR budget:** Budget carries the highest weight (**30%**), so raising or testing a slightly wider ceiling often turns Alternatives into Exact Matches.
                          - **Consider sister categories:** Rings ↔ Bands and Necklaces ↔ Chains ↔ Pendants earn 50% partial category compatibility automatically.
                        *(Note: The **AI Outfit Matcher** section on `recommend.html` also lets you upload an outfit photograph for multimodal Gemini AI recognition, matched against real in-stock JewelWise pieces with styling trade-offs.)*""",
                List.of(
                        new ChatResponse.QuickLink("Open Find Jewellery", "recommend.html"),
                        new ChatResponse.QuickLink("Browse All 70 Pieces", "shop.html")
                ),
                List.of(
                        "How does JewelWise calculate recommendation scores?",
                        "How do I understand recommendation results?",
                        "What if recommendations fail or show no exact matches?"
                ),
                null
        ));

        list.add(new TopicEntry(
                "help_recommendation_scoring",
                KnowledgeCategory.HELP_CENTRE,
                List.of(
                        "how do trade-offs work",
                        "how do tradeoffs work",
                        "how do trade offs work",
                        "how does trade-off scoring work",
                        "explain recommendation trade-offs",
                        "explain trade-offs",
                        "explain tradeoffs",
                        "what are recommendation trade-offs",
                        "how does jewelwise calculate recommendation scores",
                        "how recommendation scoring works",
                        "how does scoring work",
                        "how does match scoring work",
                        "how do recommendations work",
                        "recommendation weights",
                        "what weights does jewelwise use",
                        "how are match scores calculated",
                        "how to understand recommendation results",
                        "what do exact match and close match mean",
                        "what does alternative mean in results"
                ),
                List.of(
                        List.of("score", "scores", "scoring", "calculate", "weights", "weight", "results", "tiers", "exact match", "close match", "trade-off", "trade-offs", "tradeoff", "tradeoffs", "trade off"),
                        List.of("recommend", "recommendation", "recommendations", "jewelwise", "match", "understand", "explain", "work", "works", "how")
                ),
                List.of("budget", "category", "material", "outfit", "type", "satisfied", "alternative"),
                """
                        **How JewelWise Recommendation Scoring & Trade-Offs Work:**

                        JewelWise evaluates every piece across 5 weighted criteria: **Budget (30%)**, **Category (25%)**, **Material (20%)**, **Outfit (15%)**, and **Usage Type (10%)** (normalized across your active selections):

                        • **Budget (30%):** At or below your INR cap earns **100%**; above cap applies a smooth linear penalty decaying down to **0%** at **2×** your budget.
                        • **Category (25%):** Exact category match earns **100%**; compatible pairs (**Rings ↔ Bands** and **Necklaces ↔ Chains ↔ Pendants**) earn **50%**.
                        • **Material (20%):** Matches Gold, Silver, Platinum, Pearl, or Diamond / Stones.
                        • **Outfit (15%):** Matches Casual (Jeans & Top), Ethnic Wear, or Party Wear (Western).
                        • **Usage Type (10%):** Exact match earns **100%**, with partial compatibility credit (e.g., Professional / Work ↔ Daily Wear).

                        **Understanding Result Tiers & Trade-Offs:**
                        • **Exact Match (100%):** Satisfies every active preference with zero compromises.
                        • **Close Match (70%–99%):** Meets most criteria with minor trade-offs (labelled *Close Match (Alternative)* if no 100% match exists).
                        • **Alternative (< 70%):** Kept visible instead of an empty page so you can inspect compromises transparently, with **Satisfied (✓)**, **Partially Satisfied (~)**, and **Unsatisfied (✕)** breakdowns plus a **Ranking Explanation** on every card.""",
                List.of(
                        new ChatResponse.QuickLink("Try Preference Finder", "recommend.html")
                ),
                List.of(
                        "How do I get better recommendations on JewelWise?",
                        "What if recommendations show no exact matches?",
                        "How do I use Shop filters?"
                ),
                "Weights: Budget (30%), Category (25%), Material (20%), Outfit (15%), Usage Type (10%)."
        ));

        list.add(new TopicEntry(
                "help_product_filters",
                KnowledgeCategory.HELP_CENTRE,
                List.of(
                        "how to use product filters",
                        "how do i filter products",
                        "how do i use shop filters",
                        "how to search in shop",
                        "shop filters",
                        "sort products in jewelwise"
                ),
                List.of(
                        List.of("filter", "filters", "search", "sort", "sorting"),
                        List.of("shop", "catalogue", "products", "jewelwise", "how")
                ),
                List.of("audience", "material", "budget", "category", "reset"),
                """
                        **How to Search, Filter & Sort Products in the Shop (`shop.html`):**

                        • **Keyword Search:** Type product names, metals, stones, finishes, occasions, or an exact Product ID (such as `RIN-001`) into the search bar and click **Search** (or **Clear Search** to clear just the text query).
                        • **Attribute Dropdowns:**
                          - **Material:** Filter by All Materials, Gold, Silver, Platinum, Pearl, or Diamond / Stones.
                          - **Max Budget:** Narrow instantly to Under **₹1,500**, **₹3,000**, **₹10,000**, **₹25,000**, or **₹50,000**.
                          - **Sort By:** Switch between **Featured Order**, **Price: Low to High**, **Price: High to Low**, and **Name: A to Z**.
                        • **Audience & Category Bars:** Filter by **Shop for** (`All Products`, `Women's`, `Men's`, `Unisex`) and by **Category tabs** (`Rings`, `Bands`, `Necklaces`, `Earrings`, `Bracelets`, `Chains`, `Pendants`).
                        • **Quick Reset:** Click **Reset All Filters** next to the item count whenever you want to restore all 70 items.""",
                List.of(
                        new ChatResponse.QuickLink("Open Shop Filters", "shop.html")
                ),
                List.of(
                        "How do I compare products on JewelWise?",
                        "How do I get recommendations on JewelWise?",
                        "Show silver earrings under ₹1,500"
                ),
                null
        ));

        list.add(new TopicEntry(
                "help_compare_products",
                KnowledgeCategory.HELP_CENTRE,
                List.of(
                        "how to compare products",
                        "how do i compare products",
                        "compare products in jewelwise",
                        "how can i compare items"
                ),
                List.of(
                        List.of("compare", "comparing"),
                        List.of("products", "items", "pieces", "jewelwise", "how")
                ),
                List.of("ai", "finder", "modal", "details"),
                """
                        **How to Compare Products & Metals on JewelWise:**

                        • **1. Compare Directly in JewelWise AI:**
                          - **Two Materials:** Ask *"Compare silver and platinum jewellery"* or *"Solid gold vs gold-plated?"* to get a side-by-side property breakdown plus balanced catalogue examples (never inflated with synthetic 100% match badges).
                          - **Two Specific Pieces:** Ask *"Compare RIN-001 vs RIN-002"* using any two catalogue Product IDs to compare INR price, category, material construction note (solid vs. plated/clad), and usage types side by side.
                        • **2. Compare Ranked Matches in Find Jewellery (`recommend.html`):** Review Rank #1, #2, #3 cards side by side using their **Match %**, **Tier badge**, and **Satisfied (✓) / Partial (~) / Unsatisfied (✕)** preference lists.
                        • **3. Inspect Full Specs:** Click **View Details** (or **Quick View** in chat) to open the Product Details Modal for full finish, purity/construction note, outfit pairings, and description.""",
                List.of(
                        new ChatResponse.QuickLink("Open Preference Finder", "recommend.html"),
                        new ChatResponse.QuickLink("Browse Shop", "shop.html")
                ),
                List.of(
                        "Compare silver and platinum jewellery",
                        "Compare RIN-001 vs RIN-002",
                        "How does recommendation scoring work?"
                ),
                null
        ));

        list.add(new TopicEntry(
                "help_recommendations_fail_and_chatbot_unavailable",
                KnowledgeCategory.HELP_CENTRE,
                List.of(
                        "what to do when recommendations fail",
                        "what if no exact match",
                        "no exact matches",
                        "what to do when the chatbot becomes unavailable",
                        "what if chatbot is unavailable",
                        "what if gemini is down",
                        "when gemini is unavailable",
                        "chatbot unavailable",
                        "recommendations fail"
                ),
                List.of(
                        List.of("fail", "fails", "unavailable", "offline", "down", "timeout", "timed out", "not working", "not responding", "error", "no exact match", "no matches"),
                        List.of("recommend", "recommendations", "chatbot", "gemini", "ai", "assistant", "jewelwise")
                ),
                List.of("fallback", "catalogue mode", "retry", "reset", "spring boot"),
                """
                        **Troubleshooting Recommendations & Chatbot Availability:**

                        • **If Recommendations Show No Exact Matches or Reject Input:**
                          - Check the budget box—entering `0` or a negative number displays an inline form error (`Please enter a valid positive maximum budget in INR, or leave it blank`).
                          - If **0 Exact Matches** exist, JewelWise never leaves you with an empty wall—it surfaces **Closest Alternative Recommendations** with the exact trade-offs highlighted. Widen your budget, switch a secondary filter to **Any**, or click **Reset to Any**.
                          - If the live `/api/products` backend is unreachable on `recommend.html`, JewelWise automatically loads its built-in sample dataset (`#recSourceNotice`) so preference scoring still runs.
                        • **If Gemini / Chatbot Becomes Unavailable:**
                          - **Automatic Catalogue Mode Fallback:** When Gemini is unconfigured, rate-limited (`HTTP 429`), or times out (`28s` backend / `35s` browser limit), JewelWise AI switches seamlessly to **Catalogue Mode**, still answering general jewellery questions, comparisons, Help Centre topics, and database catalogue searches.
                          - **Backend Error Bar:** If you see *"Unable to reach JewelWise AI"*, ensure the **JewelWise backend service** and **MySQL database** are online, then click the **Retry** button inside the chat bar or browse `shop.html` / `recommend.html` directly.""",
                List.of(
                        new ChatResponse.QuickLink("Open Find Jewellery", "recommend.html"),
                        new ChatResponse.QuickLink("Browse Shop", "shop.html")
                ),
                List.of(
                        "How do I get better recommendations?",
                        "How does JewelWise calculate recommendation scores?",
                        "What does JewelWise do?"
                ),
                null
        ));

        return list;
    }
}
