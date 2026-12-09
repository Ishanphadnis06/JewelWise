package com.jewelwise.product;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

@Repository
public class ProductRepository {
    private final JdbcTemplate jdbc;

    public ProductRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final String SELECT = """
        SELECT p.product_id, p.product_name, c.category_name, p.audience, p.finish,
               p.colour, p.purity_karatage, p.is_gold,
               p.price, p.currency, p.description, p.design_details, p.dimensions,
               p.weight, p.style_characteristics, p.care_instructions, p.collection_tag,
               p.illustrative_specification, p.image_url, p.is_available,
               (SELECT GROUP_CONCAT(m.material_name ORDER BY m.material_name SEPARATOR '|')
                  FROM product_materials pm JOIN materials m ON m.material_id=pm.material_id
                 WHERE pm.product_id=p.product_id) AS material_names,
               (SELECT GROUP_CONCAT(o.outfit_name ORDER BY o.outfit_name SEPARATOR '|')
                  FROM product_outfits po JOIN outfits o ON o.outfit_id=po.outfit_id
                 WHERE po.product_id=p.product_id) AS outfit_names,
               (SELECT GROUP_CONCAT(t.type_name ORDER BY t.type_name SEPARATOR '|')
                  FROM product_usage_types pu JOIN usage_types t ON t.usage_type_id=pu.usage_type_id
                 WHERE pu.product_id=p.product_id) AS type_names
          FROM products p JOIN categories c ON c.category_id=p.category_id
        """;

    private static final Map<String, String> CATEGORY_ALIASES = Map.ofEntries(
            Map.entry("ring", "Rings"), Map.entry("rings", "Rings"),
            Map.entry("band", "Bands"), Map.entry("bands", "Bands"),
            Map.entry("necklace", "Necklaces"), Map.entry("necklaces", "Necklaces"),
            Map.entry("earring", "Earrings"), Map.entry("earrings", "Earrings"),
            Map.entry("bracelet", "Bracelets"), Map.entry("bracelets", "Bracelets"),
            Map.entry("chain", "Chains"), Map.entry("chains", "Chains"),
            Map.entry("pendant", "Pendants"), Map.entry("pendants", "Pendants")
    );

    private static final Map<String, String> MATERIAL_ALIASES = Map.ofEntries(
            Map.entry("gold", "Gold"),
            Map.entry("silver", "Silver"),
            Map.entry("platinum", "Platinum"),
            Map.entry("pearl", "Pearl"),
            Map.entry("diamond-stones", "Diamond/Stones"),
            Map.entry("diamond/stones", "Diamond/Stones"),
            Map.entry("diamond", "Diamond/Stones"),
            Map.entry("stones", "Diamond/Stones")
    );

    private static final Map<String, String> OUTFIT_ALIASES = Map.ofEntries(
            Map.entry("casual", "Casual (Jeans & Top)"),
            Map.entry("casual (jeans & top)", "Casual (Jeans & Top)"),
            Map.entry("ethnic", "Ethnic Wear"),
            Map.entry("ethnic wear", "Ethnic Wear"),
            Map.entry("party-western", "Party Wear (Western)"),
            Map.entry("party wear (western)", "Party Wear (Western)")
    );

    private static final Map<String, String> TYPE_ALIASES = Map.ofEntries(
            Map.entry("daily", "Daily Wear"),
            Map.entry("daily wear", "Daily Wear"),
            Map.entry("work", "Professional/Work"),
            Map.entry("professional/work", "Professional/Work"),
            Map.entry("professional / work", "Professional/Work"),
            Map.entry("traditional-festive", "Traditional/Festive"),
            Map.entry("traditional/festive", "Traditional/Festive"),
            Map.entry("traditional / festive", "Traditional/Festive"),
            Map.entry("partywear", "Partywear")
    );

    private static final Map<String, String> COLLECTION_ALIASES = Map.ofEntries(
            Map.entry("best_seller", "BEST_SELLER"),
            Map.entry("best-seller", "BEST_SELLER"),
            Map.entry("bestseller", "BEST_SELLER"),
            Map.entry("best sellers", "BEST_SELLER"),
            Map.entry("new_arrival", "NEW_ARRIVAL"),
            Map.entry("new-arrival", "NEW_ARRIVAL"),
            Map.entry("newarrival", "NEW_ARRIVAL"),
            Map.entry("new arrivals", "NEW_ARRIVAL"),
            Map.entry("limited_edition", "LIMITED_EDITION"),
            Map.entry("limited-edition", "LIMITED_EDITION"),
            Map.entry("limitededition", "LIMITED_EDITION"),
            Map.entry("limited edition", "LIMITED_EDITION")
    );

    private final RowMapper<ProductResponse> mapper = this::mapRow;

    private ProductResponse mapRow(ResultSet rs, int rowNum) throws SQLException {
        List<String> materials = split(rs.getString("material_names"));
        boolean isGoldValue = rs.getObject("is_gold") != null
                ? rs.getBoolean("is_gold")
                : materials.stream().anyMatch(m -> m.equalsIgnoreCase("Gold"));
        boolean illustrative = rs.getObject("illustrative_specification") == null || rs.getBoolean("illustrative_specification");
        String finish = rs.getString("finish");
        String colour = rs.getString("colour");
        String collectionTag = rs.getString("collection_tag");

        return new ProductResponse(
                rs.getString("product_id"),
                rs.getString("product_name"),
                rs.getString("category_name"),
                rs.getString("audience"),
                finish,
                (colour != null && !colour.isBlank()) ? colour : finish,
                rs.getString("purity_karatage"),
                isGoldValue,
                rs.getBigDecimal("price"),
                rs.getString("currency"),
                rs.getString("description"),
                rs.getString("design_details"),
                rs.getString("dimensions"),
                rs.getString("weight"),
                rs.getString("style_characteristics"),
                rs.getString("care_instructions"),
                (collectionTag != null && !collectionTag.isBlank()) ? collectionTag : "BEST_SELLER",
                illustrative,
                rs.getString("image_url"),
                rs.getBoolean("is_available"),
                materials,
                split(rs.getString("outfit_names")),
                split(rs.getString("type_names"))
        );
    }

    private List<String> split(String value) {
        if (value == null || value.isBlank()) return List.of();
        return Arrays.stream(value.split("\\|")).map(String::trim).filter(v -> !v.isEmpty()).toList();
    }

    public List<ProductResponse> search(String q, String category, String material,
                                        String outfit, String type, String audience,
                                        BigDecimal minBudget, BigDecimal maxBudget,
                                        String sort) {
        return search(q, category, material, outfit, type, audience, minBudget, maxBudget, sort, null);
    }

    public List<ProductResponse> search(String q, String category, String material,
                                        String outfit, String type, String audience,
                                        BigDecimal minBudget, BigDecimal maxBudget,
                                        String sort, String collection) {
        StringBuilder sql = new StringBuilder(SELECT).append(" WHERE p.is_available=TRUE ");
        List<Object> args = new ArrayList<>();

        if (q != null && !q.isBlank()) {
            sql.append(" AND (LOWER(p.product_id) LIKE ? OR LOWER(p.product_name) LIKE ? OR LOWER(p.description) LIKE ? " +
                    "OR LOWER(COALESCE(p.design_details,'')) LIKE ? OR LOWER(COALESCE(p.style_characteristics,'')) LIKE ? " +
                    "OR LOWER(COALESCE(p.colour,'')) LIKE ? OR LOWER(p.finish) LIKE ? OR LOWER(c.category_name) LIKE ? " +
                    "OR EXISTS (SELECT 1 FROM product_materials pm JOIN materials m ON m.material_id=pm.material_id " +
                    "WHERE pm.product_id=p.product_id AND LOWER(m.material_name) LIKE ?) " +
                    "OR EXISTS (SELECT 1 FROM product_outfits po JOIN outfits o ON o.outfit_id=po.outfit_id " +
                    "WHERE po.product_id=p.product_id AND LOWER(o.outfit_name) LIKE ?) " +
                    "OR EXISTS (SELECT 1 FROM product_usage_types pu JOIN usage_types ut ON ut.usage_type_id=pu.usage_type_id " +
                    "WHERE pu.product_id=p.product_id AND LOWER(ut.type_name) LIKE ?)) ");
            String term = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
            for (int i = 0; i < 11; i++) args.add(term);
        }
        addInFilter(sql, args, "c.category_name", category, CATEGORY_ALIASES);
        addExistsFilter(sql, args, "product_materials", "materials", "material_id", "material_name", material, MATERIAL_ALIASES);
        addExistsFilter(sql, args, "product_outfits", "outfits", "outfit_id", "outfit_name", outfit, OUTFIT_ALIASES);
        addExistsFilter(sql, args, "product_usage_types", "usage_types", "usage_type_id", "type_name", type, TYPE_ALIASES);

        if (collection != null && !collection.isBlank() && !collection.equalsIgnoreCase("all") && !collection.equalsIgnoreCase("any")) {
            List<String> collections = values(collection, COLLECTION_ALIASES);
            if (!collections.isEmpty()) {
                sql.append(" AND UPPER(COALESCE(p.collection_tag, 'BEST_SELLER')) IN (")
                        .append(String.join(",", Collections.nCopies(collections.size(), "UPPER(?)")))
                        .append(") ");
                args.addAll(collections);
            }
        }

        if (audience != null && !audience.isBlank() && !audience.equalsIgnoreCase("all") && !audience.equalsIgnoreCase("any")) {
            if (audience.equalsIgnoreCase("men") || audience.equalsIgnoreCase("women")) {
                sql.append(" AND p.audience IN (?, 'Unisex') ");
                args.add(audience.equalsIgnoreCase("men") ? "Men" : "Women");
            } else {
                sql.append(" AND LOWER(p.audience) = LOWER(?) ");
                args.add(normalizeAudience(audience));
            }
        }
        if (minBudget != null) {
            sql.append(" AND p.price >= ? ");
            args.add(minBudget);
        }
        if (maxBudget != null) {
            sql.append(" AND p.price <= ? ");
            args.add(maxBudget);
        }

        String orderClause = switch (sort == null ? "" : sort.trim().toLowerCase(Locale.ROOT)) {
            case "price_asc" -> " ORDER BY p.price ASC, p.product_name ASC";
            case "price_desc" -> " ORDER BY p.price DESC, p.product_name ASC";
            case "name_asc" -> " ORDER BY p.product_name ASC";
            default -> " ORDER BY c.category_id ASC, p.product_id ASC";
        };
        sql.append(orderClause);
        return jdbc.query(sql.toString(), mapper, args.toArray());
    }

    private void addInFilter(StringBuilder sql, List<Object> args, String column, String raw, Map<String, String> aliases) {
        List<String> values = values(raw, aliases);
        if (values.isEmpty()) return;
        sql.append(" AND LOWER(").append(column).append(") IN (")
                .append(String.join(",", Collections.nCopies(values.size(), "LOWER(?)")))
                .append(") ");
        args.addAll(values);
    }

    private void addExistsFilter(StringBuilder sql, List<Object> args, String bridge, String lookup,
                                 String idColumn, String valueColumn, String raw, Map<String, String> aliases) {
        List<String> values = values(raw, aliases);
        if (values.isEmpty()) return;
        sql.append(" AND EXISTS (SELECT 1 FROM ").append(bridge).append(" b JOIN ")
                .append(lookup).append(" l ON l.").append(idColumn).append("=b.").append(idColumn)
                .append(" WHERE b.product_id=p.product_id AND LOWER(l.").append(valueColumn).append(") IN (")
                .append(String.join(",", Collections.nCopies(values.size(), "LOWER(?)")))
                .append(")) ");
        args.addAll(values);
    }

    private List<String> values(String raw, Map<String, String> aliases) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("all") || raw.equalsIgnoreCase("any")) return List.of();
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(v -> !v.isEmpty())
                .map(v -> aliases != null ? aliases.getOrDefault(v.toLowerCase(Locale.ROOT), v) : v)
                .toList();
    }

    private String normalizeAudience(String value) {
        if (value.equalsIgnoreCase("men")) return "Men";
        if (value.equalsIgnoreCase("women")) return "Women";
        if (value.equalsIgnoreCase("unisex")) return "Unisex";
        return value;
    }

    public Optional<ProductResponse> findById(String id) {
        List<ProductResponse> rows = jdbc.query(SELECT + " WHERE p.product_id=? AND p.is_available=TRUE", mapper, id);
        return rows.stream().findFirst();
    }

    public Optional<ProductResponse> findAnyById(String id) {
        List<ProductResponse> rows = jdbc.query(SELECT + " WHERE p.product_id=?", mapper, id);
        return rows.stream().findFirst();
    }

    public Map<String, Object> getCatalogueMetadata() {
        List<Map<String, Object>> categoryCounts = jdbc.query(
                """
                SELECT c.category_name AS category, COUNT(p.product_id) AS productCount
                FROM categories c
                LEFT JOIN products p ON p.category_id = c.category_id AND p.is_available = TRUE
                GROUP BY c.category_id, c.category_name
                ORDER BY c.category_id
                """,
                (rs, rowNum) -> Map.of(
                        "category", rs.getString("category"),
                        "count", rs.getInt("productCount")
                )
        );
        List<String> materials = jdbc.queryForList("SELECT material_name FROM materials ORDER BY material_id", String.class);
        List<String> outfits = jdbc.queryForList("SELECT outfit_name FROM outfits ORDER BY outfit_id", String.class);
        List<String> types = jdbc.queryForList("SELECT type_name FROM usage_types ORDER BY usage_type_id", String.class);
        List<String> collections = jdbc.queryForList(
                "SELECT DISTINCT collection_tag FROM products WHERE is_available = TRUE AND collection_tag IS NOT NULL ORDER BY collection_tag",
                String.class
        );
        Map<String, Object> stats = jdbc.queryForMap(
                "SELECT COUNT(*) AS totalProducts, COALESCE(MIN(price), 0) AS minPrice, COALESCE(MAX(price), 0) AS maxPrice FROM products WHERE is_available = TRUE"
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalProducts", stats.get("totalProducts"));
        result.put("minPrice", stats.get("minPrice"));
        result.put("maxPrice", stats.get("maxPrice"));
        result.put("categories", categoryCounts);
        result.put("materials", materials);
        result.put("outfits", outfits);
        result.put("types", types);
        result.put("collections", collections);
        return result;
    }
}
