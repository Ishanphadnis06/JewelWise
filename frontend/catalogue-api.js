/* JewelWise database adapter: browser -> Spring Boot REST API (never direct MySQL). */
(function () {
    "use strict";

    const API_BASE = window.JEWELWISE_API_BASE || "http://localhost:8080/api";

    const categoryKeys = {
        "rings": "ring", "bands": "band", "necklaces": "necklace",
        "earrings": "earring", "bracelets": "bracelet", "chains": "chain", "pendants": "pendant"
    };
    const materialKeys = {
        "gold": "gold", "silver": "silver", "platinum": "platinum",
        "pearl": "pearl", "diamond/stones": "diamond-stones"
    };
    const outfitKeys = {
        "casual (jeans & top)": "casual", "ethnic wear": "ethnic", "party wear (western)": "party-western"
    };
    const typeKeys = {
        "daily wear": "daily", "professional/work": "work",
        "traditional/festive": "traditional-festive", "partywear": "partywear"
    };

    const collectionLabels = {
        "BEST_SELLER": "Best Sellers",
        "NEW_ARRIVAL": "New Arrivals",
        "LIMITED_EDITION": "Limited Edition",
        "CORE_COLLECTION": "Classic Collection"
    };

    function resolveImageUrl(rawUrl) {
        if (!rawUrl || typeof rawUrl !== "string") return "";
        const normalizedSlashes = rawUrl.trim().replace(/\\/g, "/");
        if (!normalizedSlashes) return "";

        const origin = String(API_BASE || "").replace(/\/api\/?$/, "");

        if (/^https?:\/\/(?:localhost|127\.0\.0\.1)(?::\d+)?(\/.*)$/i.test(normalizedSlashes)) {
            const pathPart = normalizedSlashes.replace(/^https?:\/\/(?:localhost|127\.0\.0\.1)(?::\d+)?/i, "");
            if (/^\/(?:frontend\/)?assets\//i.test(pathPart)) {
                return pathPart.replace(/^\/(?:frontend\/)?/i, "");
            }
            if (/^\/api\/products\/images\/[^?#]+(?:\?.*)?$/i.test(pathPart)) {
                return origin ? `${origin}${pathPart}` : pathPart;
            }
        }

        const frontendAssetMatch = normalizedSlashes.match(/(?:^|\/)frontend\/(assets\/.+)$/i);
        if (frontendAssetMatch) {
            return frontendAssetMatch[1];
        }
        if (normalizedSlashes.startsWith("./assets/")) {
            return normalizedSlashes.slice(2);
        }
        if (normalizedSlashes.startsWith("/assets/")) {
            return normalizedSlashes.slice(1);
        }
        if (normalizedSlashes.startsWith("assets/")) {
            return normalizedSlashes;
        }
        if (/^\/?products\/(?:rings|bands|necklaces|earrings|bracelets|chains|pendants)-\d+\.(?:jpe?g|png|webp)$/i.test(normalizedSlashes)) {
            return `assets/${normalizedSlashes.replace(/^\/+/, "")}`;
        }
        if (/^(?:rings|bands|necklaces|earrings|bracelets|chains|pendants)-\d+\.(?:jpe?g|png|webp)$/i.test(normalizedSlashes)) {
            return `assets/products/${normalizedSlashes}`;
        }

        if (/^api\/products\/images\//i.test(normalizedSlashes)) {
            const withSlash = `/${normalizedSlashes}`;
            return origin ? `${origin}${withSlash}` : withSlash;
        }
        if (normalizedSlashes.startsWith("/api/")) {
            return origin ? `${origin}${normalizedSlashes}` : normalizedSlashes;
        }
        return normalizedSlashes;
    }

    function toProduct(row) {
        const mats = Array.isArray(row.materials) ? row.materials : [];
        const outfits = Array.isArray(row.outfits) ? row.outfits : (Array.isArray(row.pairedOutfits) ? row.pairedOutfits : []);
        const types = Array.isArray(row.types) ? row.types : (Array.isArray(row.suitableOccasions) ? row.suitableOccasions : []);
        const categoryKey = categoryKeys[String(row.category || "").toLowerCase()] || "other";
        const mappedMaterialKeys = mats.map(m => materialKeys[String(m).toLowerCase()]).filter(Boolean);
        const material = mats.join(" + ") || "Unspecified";
        const price = Number(row.price != null ? row.price : (row.priceInr || 0));
        const audience = String(row.audience || "Unisex").toLowerCase();
        const svgType = categoryKey === "earring" ? "earring" : categoryKey;
        const labels = values => values.map(v => v);

        const rawIsGold = typeof row.isGold === "boolean"
            ? row.isGold
            : mappedMaterialKeys.includes("gold");

        const purityKaratage = row.purityKaratage && String(row.purityKaratage).trim()
            ? String(row.purityKaratage).trim()
            : "";

        const collectionTag = String(row.collectionTag || "CORE_COLLECTION").toUpperCase();
        const designDetails = (row.designDetails && String(row.designDetails).trim()) || row.description || "";
        const dimensions = (row.dimensions && String(row.dimensions).trim()) || "See illustrative sizing specification.";
        const weight = (row.weight && String(row.weight).trim()) || "See illustrative specification.";
        const styleCharacteristics = (row.styleCharacteristics && String(row.styleCharacteristics).trim()) || "";
        const careInstructions = (row.careInstructions && String(row.careInstructions).trim())
            || "Wipe gently with a soft dry lint-free microfibre cloth and store separately away from moisture.";
        const finish = (row.finish && String(row.finish).trim()) || "Not specified";
        const colour = (row.colour && String(row.colour).trim()) || finish || "Not specified";
        const rawImageCandidate = row.imageUrl
            || row.image_url
            || row.image
            || row.imagePath
            || (row.imageFilename ? `assets/products/${row.imageFilename}` : "");
        const resolvedImageUrl = resolveImageUrl(rawImageCandidate);
        const illustrativeSpecification = row.illustrativeSpecification !== false;

        const specAndFinishText = [purityKaratage, finish, material].filter(Boolean).join(" ");
        const hasPlatedTerms = /\b(plated|plating|vermeil|electroplated|gold[\s-]*filled|flash[\s-]*plated|clad|bonded|coat(?:ed|ing)?)\b/i.test(specAndFinishText);
        const hasNonSolidGoldNote = /not\s+solid\s+gold|non[\s-]*gold/i.test(specAndFinishText);
        const hasGoldToneTerm = /\bgold[\s-]*tone\b/i.test(specAndFinishText);

        const isGoldPlatedFinish = Boolean(
            rawIsGold && (hasPlatedTerms || hasNonSolidGoldNote || hasGoldToneTerm)
        );

        const isGoldToneNonGoldCore = Boolean(
            !rawIsGold && (
                hasGoldToneTerm ||
                /\bgold[\s-]*(plated|plating|vermeil|flash)\b/i.test(specAndFinishText) ||
                (/\bgold[\s-]*tone\b/i.test(colour) && (hasPlatedTerms || /\b(brass|alloy|copper|steel|zinc)\b/i.test(purityKaratage)))
            )
        );

        const isPlated = Boolean(isGoldPlatedFinish || hasPlatedTerms || (isGoldToneNonGoldCore && hasPlatedTerms));
        const isGold = rawIsGold;
        const isSolidGold = Boolean(isGold && !isPlated && !isGoldPlatedFinish && !hasNonSolidGoldNote);
        const solidGoldPurity = isSolidGold ? purityKaratage : "";

        const materialDisplay = (() => {
            if (isSolidGold) {
                return purityKaratage ? `${material} (${purityKaratage})` : material;
            }
            if (isGoldPlatedFinish) {
                const baseDetail = purityKaratage || "Gold-Plated Brass/Alloy (Not Solid Gold)";
                const stoneExtra = mappedMaterialKeys.includes("diamond-stones") && !/stone|crystal|kundan|zirconia|onyx/i.test(baseDetail)
                    ? " + Diamond/Stones"
                    : "";
                return /not\s+solid\s+gold/i.test(baseDetail)
                    ? `${baseDetail}${stoneExtra}`
                    : `${baseDetail}${stoneExtra} (Not Solid Gold)`;
            }
            if (purityKaratage) {
                const hasSecondaryStone = mappedMaterialKeys.includes("diamond-stones") && !/stone|crystal|zirconia|diamond/i.test(purityKaratage);
                const coreDetail = mappedMaterialKeys.includes("pearl") && !/pearl/i.test(purityKaratage)
                    ? `${material} (${purityKaratage})`
                    : purityKaratage;
                return hasSecondaryStone ? `${coreDetail} + Diamond/Stones` : coreDetail;
            }
            if (isGoldToneNonGoldCore) {
                return `${material} (${finish} — Non-Gold Core, Not Solid Gold)`;
            }
            return material;
        })();

        const materialSummary = (() => {
            if (isSolidGold) {
                const karatMatch = purityKaratage.match(/\b(24k|22k|18k|14k)\b/i);
                const karatPrefix = karatMatch ? `${karatMatch[1].toUpperCase()} Solid Gold` : "Solid Gold";
                const extras = mats.filter(m => String(m).toLowerCase() !== "gold");
                return extras.length ? `${karatPrefix} + ${extras.join(" + ")}` : karatPrefix;
            }
            if (isGoldPlatedFinish) {
                const karatMatch = purityKaratage.match(/\b(24k|22k|18k|14k)\b/i);
                const karatPrefix = karatMatch ? `${karatMatch[1].toUpperCase()} Gold-Plated` : "Gold-Plated";
                const baseMetalMatch = purityKaratage.match(/stainless[\s/-]*brass|copper[\s-]*brass|brass\/steel|brass|hypoallergenic alloy|alloy/i);
                const baseMetal = baseMetalMatch ? baseMetalMatch[0] : "Base Metal";
                const extras = mats.filter(m => String(m).toLowerCase() !== "gold");
                const extraStr = extras.length ? ` + ${extras.join(" + ")}` : "";
                return `${karatPrefix} ${baseMetal}${extraStr} (Not Solid Gold)`;
            }
            if (isGoldToneNonGoldCore) {
                if (mappedMaterialKeys.includes("pearl")) {
                    return isPlated
                        ? "Freshwater Pearl with Gold-Tone Plated Accessory (Non-Gold Core)"
                        : "Freshwater Pearl with Gold-Tone Clasp (Non-Gold Core)";
                }
                return isPlated
                    ? `${material} with Gold-Tone Plated Brass (Non-Gold Core)`
                    : `${material} with Gold-Tone Setting (Non-Gold Core)`;
            }
            if (mappedMaterialKeys.includes("pearl") && isPlated) {
                return "Freshwater Pearl with Plated Accessory (Non-Gold Core)";
            }
            if (mappedMaterialKeys.includes("platinum")) {
                if (/clad/i.test(purityKaratage)) return "950 Platinum-Clad 925 Silver";
                if (/bonded/i.test(purityKaratage)) return "950 Platinum-Bonded 925 Silver";
                const extras = mats.filter(m => String(m).toLowerCase() !== "platinum");
                return extras.length ? `950 Solid Platinum + ${extras.join(" + ")}` : "950 Solid Platinum";
            }
            if (mappedMaterialKeys.includes("silver")) {
                if (/plated/i.test(purityKaratage)) return "925 Sterling Silver Plated Over Core";
                if (/oxidised/i.test(purityKaratage)) return "Oxidised 925 Sterling Silver";
                const extras = mats.filter(m => String(m).toLowerCase() !== "silver");
                return extras.length ? `925 Sterling Silver + ${extras.join(" + ")}` : "925 Sterling Silver";
            }
            if (isPlated && mappedMaterialKeys.includes("diamond-stones")) {
                return /rhodium/i.test(purityKaratage)
                    ? `${material} in Rhodium-Plated Setting (Non-Gold Core)`
                    : `${material} in Plated Setting (Non-Gold Core)`;
            }
            return material;
        })();

        const finishDisplay = (() => {
            if (isGoldPlatedFinish) {
                return /not\s+solid\s+gold/i.test(finish)
                    ? finish
                    : `${finish} — Gold-Plated Finish (Not Solid Gold)`;
            }
            if (isGoldToneNonGoldCore && !/plated|gold[\s-]*tone/i.test(finish)) {
                if (mappedMaterialKeys.includes("pearl")) {
                    return isPlated
                        ? `${finish} (with gold-tone plated accessory — non-gold core)`
                        : `${finish} (with gold-tone clasp — non-gold core)`;
                }
                return isPlated
                    ? `${finish} — Gold-Tone Plated Setting (Non-Gold Core)`
                    : `${finish} (Non-Gold Core)`;
            }
            if (isPlated && mappedMaterialKeys.includes("pearl") && !/plated/i.test(finish)) {
                return `${finish} (with plated accessory — non-gold core)`;
            }
            if (isPlated && mappedMaterialKeys.includes("silver") && !/plated/i.test(finish)) {
                return `${finish} — Silver-Plated Over Core`;
            }
            if (isPlated && mappedMaterialKeys.includes("platinum") && !/clad|bonded|plated/i.test(finish)) {
                return /clad/i.test(purityKaratage)
                    ? `${finish} — 950 Platinum-Clad 925 Silver`
                    : `${finish} — 950 Platinum-Bonded 925 Silver`;
            }
            if (isPlated && mappedMaterialKeys.includes("diamond-stones") && !/plated/i.test(finish)) {
                return `${finish} (in plated non-gold setting)`;
            }
            return finish;
        })();

        return {
            id: row.id || row.productId,
            name: row.name,
            category: row.category,
            categoryKey,
            audience,
            audienceLabel: audience === "women" ? "Women's" : audience === "men" ? "Men's" : "Unisex",
            material,
            materialDisplay,
            materialSummary,
            metal: materialDisplay,
            materialKeys: mappedMaterialKeys,
            metalFamily: isGold ? (isGoldPlatedFinish ? "gold-plated-db" : "gold-database") : "database-material",
            isPlated,
            isGold,
            isSolidGold,
            isGoldPlatedFinish,
            isGoldToneNonGoldCore,
            solidGoldPurity,
            purityKaratage,
            colour,
            price,
            priceFormatted: new Intl.NumberFormat("en-IN", { style: "currency", currency: row.currency || "INR", maximumFractionDigits: 0 }).format(price),
            dimensions,
            weight,
            finish,
            finishDisplay,
            styleCharacteristics,
            careInstructions,
            designDetails,
            collectionTag,
            collectionLabel: collectionLabels[collectionTag] || "JewelWise Collection",
            illustrativeSpecification,
            occasion: types.join(", "),
            occasionKeys: types.map(t => typeKeys[String(t).toLowerCase()]).filter(Boolean),
            typeKeys: types.map(t => typeKeys[String(t).toLowerCase()]).filter(Boolean),
            typeLabels: labels(types),
            outfitKeys: outfits.map(o => outfitKeys[String(o).toLowerCase()]).filter(Boolean),
            outfitLabels: labels(outfits),
            imageUrl: resolvedImageUrl,
            available: row.available !== false,
            stockQuantity: row.stockQuantity !== undefined && row.stockQuantity !== null && Number.isFinite(Number(row.stockQuantity))
                ? Math.max(0, Number(row.stockQuantity))
                : 25,
            inStock: row.available !== false && (row.stockQuantity === undefined || row.stockQuantity === null || Number(row.stockQuantity) > 0),
            shortDescription: row.description || "Product details are not available.",
            customerDetails: {
                customerDescription: row.description || "Product details are not available.",
                madeOf: materialDisplay,
                lookAndDesign: designDetails,
                size: dimensions,
                weight,
                style: styleCharacteristics,
                careTip: careInstructions
            },
            tags: [...mats, ...outfits, ...types, ...(styleCharacteristics ? styleCharacteristics.split(",").map(s => s.trim()).filter(Boolean) : [])],
            svgType,
            specifications: {
                purityKaratage: solidGoldPurity,
                materialComposition: materialDisplay,
                dimensions,
                weight,
                finish: finishDisplay,
                colour,
                styleCharacteristics
            },
            databaseRecord: true
        };
    }

    async function load(options) {
        const pageParams = new URLSearchParams(window.location.search);
        const apiParams = new URLSearchParams();
        const hasOverrideQuery = options && typeof options === "object" && Object.prototype.hasOwnProperty.call(options, "query");
        const query = hasOverrideQuery ? String(options.query || "").trim() : (pageParams.get("q") || "").trim();
        const collection = options && typeof options === "object" && options.collection ? String(options.collection).trim() : "";

        if (query) apiParams.set("q", query);
        if (collection) apiParams.set("collection", collection);

        const suffix = apiParams.toString() ? `?${apiParams.toString()}` : "";
        const response = await fetch(`${API_BASE}/products${suffix}`);
        if (!response.ok) throw new Error(`Catalogue API returned ${response.status}`);
        const rows = await response.json();
        if (!Array.isArray(rows)) throw new Error("Catalogue API returned an unexpected response.");
        SAMPLE_PRODUCTS = rows.map(toProduct);
        window.JEWELWISE_CATALOGUE_SOURCE = "mysql-api";
        return SAMPLE_PRODUCTS;
    }

    window.JewelWiseCatalogue = { API_BASE, load, toProduct, resolveImageUrl };
})();
