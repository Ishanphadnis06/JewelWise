package com.jewelwise.chat;

import com.jewelwise.product.ProductRepository;
import com.jewelwise.product.ProductResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ChatService {

    private static final Pattern UNDER_PRICE_PATTERN = Pattern.compile("(?:under|below|less than|max|budget|within|upto|up to)\\s*(?:rs\\.?|inr|₹)?\\s*(\\d+(?:,\\d+)*)");
    private static final Pattern OVER_PRICE_PATTERN = Pattern.compile("(?:above|over|more than|min|at least)\\s*(?:rs\\.?|inr|₹)?\\s*(\\d+(?:,\\d+)*)");
    private static final Pattern PRODUCT_ID_PATTERN = Pattern.compile("\\b(RIN|BAN|NEC|EAR|BRA|CHA|PEN)-(\\d{3})\\b", Pattern.CASE_INSENSITIVE);

    private final ProductRepository products;

    public ChatService(ProductRepository products) {
        this.products = products;
    }

    public ChatResponse respond(String rawMessage) {
        String msg = rawMessage == null ? "" : rawMessage.trim();
        String lower = msg.toLowerCase(Locale.ROOT);

        // 1. Direct Product ID lookup
        Matcher idMatcher = PRODUCT_ID_PATTERN.matcher(msg);
        if (idMatcher.find()) {
            String pid = idMatcher.group(0).toUpperCase(Locale.ROOT);
            Optional<ProductResponse> found = products.findById(pid);
            if (found.isPresent()) {
                ProductResponse p = found.get();
                return new ChatResponse(
                        formatProductSummary(p),
                        List.of(p),
                        List.of(
                                new ChatResponse.QuickLink("Browse " + p.category(), "shop.html?category=" + p.category()),
                                new ChatResponse.QuickLink("Compare in Finder", "recommend.html")
                        )
                );
            }
        }

        // 2. Greeting / Help
        if (lower.matches("^(hi|hello|hey|namaste|good morning|good evening|help|start).*") && lower.length() < 32) {
            return new ChatResponse(
                    "Hello! I am the JewelWise Jewellery Assistant. I can search our 70-piece catalogue, check real prices in INR, explain materials (Gold, Silver, Platinum, Pearl, Diamond/Stones), or help you understand recommendation trade-offs. Try asking: \"Show gold rings under ₹15,000\" or \"Tell me about platinum vs silver\".",
                    List.of(),
                    List.of(
                            new ChatResponse.QuickLink("Browse All 70 Pieces", "shop.html"),
                            new ChatResponse.QuickLink("Find My Jewellery", "recommend.html")
                    )
            );
        }

        // 3. Trade-off / Recommendation methodology questions
        if (containsAny(lower, "trade-off", "trade-offs", "tradeoff", "tradeoffs", "trade off", "trade offs", "recommend", "how does jewelwise work", "scoring", "match score", "exact match", "alternative")) {
            if (!hasCatalogueFilterSignal(lower)) {
                return new ChatResponse(
                        "JewelWise evaluates every piece across 5 weighted criteria: Budget (30%), Category (25%), Material (20%), Outfit (15%), and Usage Type (10%).\n" +
                        "• Exact Match (100%): satisfies all active preferences.\n" +
                        "• Close Match (70–99%): meets most criteria with minor compromises (e.g., slight budget stretch or related category like Ring ↔ Band).\n" +
                        "• Alternative (<70%): stays visible so you can compare trade-offs honestly instead of seeing zero results. You can also mark criteria as Essential in Find Jewellery.",
                        List.of(),
                        List.of(new ChatResponse.QuickLink("Open Preference Finder", "recommend.html"))
                );
            }
        }

        // 4. Delivery / Cart / Payment questions
        if (containsAny(lower, "delivery", "shipping", "cod", "cash on delivery", "payment", "pay")) {
            return new ChatResponse(
                    "JewelWise offers free insured delivery on orders of ₹2,000 or more (₹99 standard delivery below ₹2,000). At checkout, you can test our simulated academic payment flow with UPI, Card, NetBanking, or Cash on Delivery—no real financial transaction occurs.",
                    List.of(),
                    List.of(
                            new ChatResponse.QuickLink("View Cart", "cart.html"),
                            new ChatResponse.QuickLink("Browse Catalogue", "shop.html")
                    )
            );
        }

        // 5. Material knowledge questions (when not specifically asking to list/buy products)
        String detectedMaterial = detectMaterial(lower);
        if (detectedMaterial != null && containsAny(lower, "care", "clean", "difference", "vs", "tarnish", "what is", "about", "explain", "durable", "daily")) {
            List<ProductResponse> matSamples = products.search(null, detectCategory(lower), detectedMaterial, null, null, null, null, null, "price_asc")
                    .stream().limit(3).toList();
            return new ChatResponse(
                    explainMaterial(detectedMaterial) + "\n\nHere are a few " + detectedMaterial + " pieces from our catalogue:",
                    matSamples,
                    List.of(
                            new ChatResponse.QuickLink("Filter " + detectedMaterial + " in Shop", "shop.html?q=" + encode(detectedMaterial)),
                            new ChatResponse.QuickLink("Match by Preferences", "recommend.html")
                    )
            );
        }

        // 6. Categories overview
        if (containsAny(lower, "categories", "what do you sell", "what types", "catalogue", "how many products") && detectCategory(lower) == null && detectedMaterial == null) {
            return new ChatResponse(
                    "Our database catalogue has exactly 70 pieces—10 items in each of 7 categories: Rings, Bands, Necklaces, Earrings, Bracelets, Chains, and Pendants. Prices range from ₹499 to ₹40,361.",
                    List.of(),
                    List.of(
                            new ChatResponse.QuickLink("Rings", "shop.html?category=ring"),
                            new ChatResponse.QuickLink("Necklaces", "shop.html?category=necklace"),
                            new ChatResponse.QuickLink("Earrings", "shop.html?category=earring"),
                            new ChatResponse.QuickLink("Bracelets", "shop.html?category=bracelet")
                    )
            );
        }

        // 7. Extract structured filters from user query and search real MySQL catalogue
        String category = detectCategory(lower);
        String material = detectedMaterial;
        String outfit = detectOutfit(lower);
        String type = detectType(lower);
        String audience = detectAudience(lower);
        BigDecimal maxBudget = extractPrice(UNDER_PRICE_PATTERN, lower);
        BigDecimal minBudget = extractPrice(OVER_PRICE_PATTERN, lower);

        // Standalone price-only mention like "₹1500" or "15000" if combined with "price" or "budget"
        if (maxBudget == null && containsAny(lower, "budget", "under", "cheap", "affordable", "lowest")) {
            if (containsAny(lower, "cheap", "affordable", "lowest", "budget-friendly")) {
                maxBudget = new BigDecimal("2000");
            }
        }

        String sort = containsAny(lower, "expensive", "highest", "luxury", "premium") ? "price_desc" : "price_asc";

        // First try structured filter query if any structured criteria matched
        List<ProductResponse> matches = List.of();
        if (category != null || material != null || outfit != null || type != null || audience != null || maxBudget != null || minBudget != null) {
            matches = products.search(null, category, material, outfit, type, audience, minBudget, maxBudget, sort);
        }

        // Also check direct product name / keyword search if no structured matches or if user asked about a specific name
        if (matches.isEmpty()) {
            String keyword = extractKeyword(lower);
            if (!keyword.isBlank()) {
                matches = products.search(keyword, null, null, null, null, null, minBudget, maxBudget, sort);
            }
        }

        // Check individual meaningful words if still empty (e.g., "how much is shamsi ring")
        if (matches.isEmpty()) {
            List<ProductResponse> all = products.search(null, null, null, null, null, null, null, null, "name_asc");
            List<String> tokens = Arrays.stream(lower.replaceAll("[^a-z0-9 ]", " ").split("\\s+"))
                    .filter(t -> t.length() >= 4 && !STOP_WORDS.contains(t))
                    .toList();
            if (!tokens.isEmpty()) {
                matches = all.stream()
                        .filter(p -> {
                            String hay = (p.name() + " " + p.category() + " " + p.finish() + " " + p.description() + " " + String.join(" ", p.materials())).toLowerCase(Locale.ROOT);
                            return tokens.stream().anyMatch(hay::contains);
                        })
                        .limit(5)
                        .toList();
            }
        }

        if (!matches.isEmpty()) {
            List<ProductResponse> top = matches.stream().limit(4).toList();
            StringBuilder reply = new StringBuilder();
            if (matches.size() == 1) {
                reply.append(formatProductSummary(matches.get(0)));
            } else {
                reply.append("I found ").append(matches.size()).append(" matching piece");
                if (matches.size() > 1) reply.append("s");
                reply.append(" in the JewelWise database");
                if (maxBudget != null) {
                    reply.append(" within ₹").append(formatInr(maxBudget));
                }
                reply.append(". Here ").append(top.size() == 1 ? "is the top option" : "are the top " + top.size() + " options").append(":");
            }

            List<ChatResponse.QuickLink> links = new ArrayList<>();
            if (category != null) {
                links.add(new ChatResponse.QuickLink("View All " + category, "shop.html?category=" + encode(category)));
            } else {
                links.add(new ChatResponse.QuickLink("Open Full Shop", "shop.html"));
            }
            links.add(new ChatResponse.QuickLink("Get Trade-off Analysis", "recommend.html"));
            return new ChatResponse(reply.toString(), top, links);
        }

        // If structured query returned 0 (e.g. "platinum earrings" or "rings under 500"), give honest trade-off guidance!
        if (category != null || material != null || maxBudget != null) {
            List<ProductResponse> fallback = products.search(null, category, null, null, null, null, null, null, "price_asc")
                    .stream().limit(3).toList();
            if (fallback.isEmpty() && material != null) {
                fallback = products.search(null, null, material, null, null, null, null, null, "price_asc")
                        .stream().limit(3).toList();
            }
            String advice = "No exact database match satisfied all of those constraints simultaneously. " +
                    "In JewelWise's Find Jewellery tool, you can relax one criterion (like budget or material) to see ranked Close Matches and honest trade-offs. " +
                    (fallback.isEmpty() ? "" : "Here are the closest catalogue alternatives:");
            return new ChatResponse(
                    advice,
                    fallback,
                    List.of(new ChatResponse.QuickLink("Compare Alternatives in Finder", "recommend.html"))
            );
        }

        return new ChatResponse(
                "I couldn't match a specific product from that message, and I never invent items outside our 70-piece catalogue. Try asking for a category (Rings, Bands, Necklaces, Earrings, Bracelets, Chains, Pendants), a material (Gold, Silver, Platinum, Pearl, Diamond/Stones), or a budget like \"earrings under 1500\".",
                List.of(),
                List.of(
                        new ChatResponse.QuickLink("Browse All 70 Products", "shop.html"),
                        new ChatResponse.QuickLink("Find Jewellery", "recommend.html")
                )
        );
    }

    private String formatProductSummary(ProductResponse p) {
        return String.format(
                "%s (%s, %s) — %s finish, made with %s, priced at ₹%s. %s",
                p.name(),
                p.id(),
                p.category(),
                p.finish() != null ? p.finish() : "Classic",
                p.materials().isEmpty() ? "unspecified material" : String.join(" & ", p.materials()),
                formatInr(p.price()),
                p.description()
        );
    }

    private String explainMaterial(String material) {
        return switch (material) {
            case "Gold" -> "Gold (Yellow Gold & Rose Gold) offers warm lustre and strong tarnish resistance, making it ideal for daily wear and heirlooms, though it sits at a higher price tier than silver.";
            case "Silver" -> "925 & Oxidised Silver give you crisp, versatile styling at an accessible price point (₹499–₹1,799 in our catalogue). Keep silver dry and store it in an airtight pouch to minimize tarnishing.";
            case "Platinum" -> "Platinum is a naturally white, hypoallergenic, high-density precious metal that resists oxidation and retains its tone over time, though it carries a premium budget requirement.";
            case "Pearl" -> "Freshwater Pearl adds timeless elegance for ethnic, formal, and workwear looks. Avoid direct perfume or harsh chemicals and wipe pearls gently with a soft cloth after wearing.";
            case "Diamond/Stones" -> "Diamond & Stone pieces (including ruby, emerald, zircon, kundan, and crystal accents) deliver high visual brilliance for festive and partywear occasions.";
            default -> "JewelWise covers Gold, Silver, Platinum, Pearl, and Diamond/Stones across 70 structured pieces.";
        };
    }

    private boolean hasCatalogueFilterSignal(String lower) {
        return detectCategory(lower) != null || detectMaterial(lower) != null ||
                UNDER_PRICE_PATTERN.matcher(lower).find() || OVER_PRICE_PATTERN.matcher(lower).find();
    }

    private String detectCategory(String lower) {
        if (containsAny(lower, "ring", "rings")) return "Rings";
        if (containsAny(lower, "band", "bands")) return "Bands";
        if (containsAny(lower, "necklace", "necklaces", "choker")) return "Necklaces";
        if (containsAny(lower, "earring", "earrings", "stud", "studs", "hoop", "hoops", "jhumka", "jhumkas")) return "Earrings";
        if (containsAny(lower, "bracelet", "bracelets", "cuff", "cuffs")) return "Bracelets";
        if (containsAny(lower, "chain", "chains")) return "Chains";
        if (containsAny(lower, "pendant", "pendants")) return "Pendants";
        return null;
    }

    private String detectMaterial(String lower) {
        if (containsAny(lower, "platinum")) return "Platinum";
        if (containsAny(lower, "pearl")) return "Pearl";
        if (containsAny(lower, "diamond", "ruby", "emerald", "zircon", "crystal", "kundan", "stone")) return "Diamond/Stones";
        if (containsAny(lower, "silver")) return "Silver";
        if (containsAny(lower, "gold", "rose gold", "yellow gold")) return "Gold";
        return null;
    }

    private String detectOutfit(String lower) {
        if (containsAny(lower, "ethnic", "saree", "kurta", "lehenga", "traditional")) return "Ethnic Wear";
        if (containsAny(lower, "western", "gown", "cocktail", "party wear")) return "Party Wear (Western)";
        if (containsAny(lower, "casual", "jeans", "everyday", "t-shirt")) return "Casual (Jeans & Top)";
        return null;
    }

    private String detectType(String lower) {
        if (containsAny(lower, "office", "work", "professional", "formal")) return "Professional/Work";
        if (containsAny(lower, "festive", "wedding", "traditional", "puja")) return "Traditional/Festive";
        if (containsAny(lower, "party", "partywear", "evening")) return "Partywear";
        if (containsAny(lower, "daily", "everyday")) return "Daily Wear";
        return null;
    }

    private String detectAudience(String lower) {
        if (containsAny(lower, "women", "woman", "ladies", "her", "girl")) return "Women";
        if (containsAny(lower, "men", "man", "mens", "him", "boy")) return "Men";
        if (containsAny(lower, "unisex")) return "Unisex";
        return null;
    }

    private BigDecimal extractPrice(Pattern pattern, String lower) {
        Matcher m = pattern.matcher(lower);
        if (!m.find()) return null;
        try {
            return new BigDecimal(m.group(1).replace(",", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String extractKeyword(String lower) {
        String cleaned = lower
                .replaceAll("(how much is|what is the price of|price of|show me|find me|find|search for|search|looking for|tell me about|recommend|suggest|please|can you)", " ")
                .replaceAll("[^a-z0-9\\s-]", " ")
                .trim()
                .replaceAll("\\s+", " ");
        return cleaned;
    }

    private boolean containsAny(String text, String... phrases) {
        for (String p : phrases) {
            if (Pattern.compile("\\b" + Pattern.quote(p) + "\\b").matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    private String formatInr(BigDecimal amount) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.of("en", "IN"));
        nf.setMaximumFractionDigits(0);
        return nf.format(amount);
    }

    private String encode(String val) {
        return java.net.URLEncoder.encode(val, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static final Set<String> STOP_WORDS = Set.of(
            "what", "which", "where", "when", "have", "with", "this", "that", "from",
            "your", "about", "much", "does", "cost", "price", "show", "find", "want",
            "need", "some", "best", "good", "nice", "jewelwise", "jewellery", "jewelry"
    );
}
