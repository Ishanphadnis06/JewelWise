/**
 * JewelWise - Multi-Criteria Preference Recommendation Engine
 *
 * Evaluates 5 customer preference dimensions:
 * 1. Budget (30)
 * 2. Category (25)
 * 3. Material (20) — Gold, Silver, Platinum, Pearl, Diamond / Stones
 * 4. Outfit (15)   — Casual (Jeans & Top), Ethnic Wear, Party Wear (Western)
 * 5. Type (10)     — Daily Wear, Professional / Work, Traditional / Festive, Partywear
 *
 * Supports Essential vs. Flexible preference priority per criterion:
 * - Flexible (default): partial compromises remain ranked alongside exact matches.
 * - Essential: items that do not fully satisfy the criterion are separated into
 *   excludedRecommendations with explicit reasons rather than mixed into primary picks.
 */

const RecommendationEngine = (function () {
  'use strict';

  const CRITERIA_WEIGHTS = {
    budget: 30,
    category: 25,
    material: 20,
    outfit: 15,
    type: 10
  };

  const CLASSIFICATION_THRESHOLDS = {
    EXACT_SCORE: 100,
    CLOSE_SCORE: 70
  };

  const DIMENSION_NAMES = {
    budget: 'Budget',
    category: 'Category',
    material: 'Material',
    outfit: 'Outfit',
    type: 'Type'
  };

  function getDimensionLabel(dimensionKey, valueKey) {
    if (typeof PREFERENCE_OPTIONS !== 'undefined' && PREFERENCE_OPTIONS[dimensionKey]) {
      const option = PREFERENCE_OPTIONS[dimensionKey].find(opt => opt.key === valueKey);
      if (option) return option.label;
    }
    return valueKey;
  }

  function normalizePriority(rawPriority) {
    return String(rawPriority || '').toLowerCase() === 'essential' ? 'essential' : 'flexible';
  }

  /**
   * 1. Budget Satisfaction Calculation:
   * - Within or below budget: 1.0.
   * - Above budget: linear penalty decaying to 0.0 at 2x maxBudget.
   */
  function calculateBudgetSatisfaction(maxBudget, minBudget, productPrice) {
    if (typeof maxBudget !== 'number' || isNaN(maxBudget) || maxBudget <= 0) {
      return {
        isActive: false,
        satisfaction: 1.0,
        diff: 0,
        formattedDiff: '₹0',
        overrunPercent: 0,
        withinBudget: true,
        explanation: 'No budget boundary specified.'
      };
    }

    if (productPrice <= maxBudget) {
      const savings = maxBudget - productPrice;
      const isBelowMin = typeof minBudget === 'number' && !isNaN(minBudget) && productPrice < minBudget;

      return {
        isActive: true,
        satisfaction: 1.0,
        diff: savings,
        formattedDiff: `-₹${savings.toLocaleString('en-IN')}`,
        overrunPercent: 0,
        withinBudget: true,
        isBelowMin,
        explanation: isBelowMin
          ? `Priced at ₹${productPrice.toLocaleString('en-IN')}, below your optional minimum of ₹${minBudget.toLocaleString('en-IN')} and within your ₹${maxBudget.toLocaleString('en-IN')} limit.`
          : `Priced at ₹${productPrice.toLocaleString('en-IN')}, within your ₹${maxBudget.toLocaleString('en-IN')} budget.`
      };
    }

    const overrun = productPrice - maxBudget;
    const overrunRatio = overrun / maxBudget;
    const rawSatisfaction = Math.max(0.0, 1.0 - overrunRatio);
    const satisfaction = Math.round(rawSatisfaction * 1000) / 1000;
    const overrunPercent = Math.round(overrunRatio * 100);

    const explanation = satisfaction <= 0.0
      ? `Priced at ₹${productPrice.toLocaleString('en-IN')}, which is at or above twice your ₹${maxBudget.toLocaleString('en-IN')} budget (+${overrunPercent}% stretch).`
      : `Exceeds your ₹${maxBudget.toLocaleString('en-IN')} budget by ₹${overrun.toLocaleString('en-IN')} (+${overrunPercent}% stretch).`;

    return {
      isActive: true,
      satisfaction,
      diff: overrun,
      formattedDiff: `+₹${overrun.toLocaleString('en-IN')}`,
      overrunPercent,
      withinBudget: false,
      isBelowMin: false,
      explanation
    };
  }

  /**
   * 2. Category Satisfaction Calculation:
   * - Exact category: 1.0
   * - Rings <-> Bands: 0.5
   * - Necklaces <-> Chains <-> Pendants: 0.5
   * - Other categories: 0.0
   */
  function calculateCategorySatisfaction(targetCategory, product) {
    if (!targetCategory || targetCategory === 'any') {
      return { isActive: false, satisfaction: 1.0, status: 'unspecified', explanation: 'All jewellery categories eligible.' };
    }

    const targetLabel = getDimensionLabel('categories', targetCategory);
    const prodCatKey = product.categoryKey;
    const prodCatName = product.category || prodCatKey;

    if (prodCatKey === targetCategory) {
      return {
        isActive: true,
        satisfaction: 1.0,
        status: 'exact',
        explanation: `Exact category match: ${prodCatName}.`
      };
    }

    const isFingerCompatible = (targetCategory === 'ring' && prodCatKey === 'band') ||
                               (targetCategory === 'band' && prodCatKey === 'ring');
    if (isFingerCompatible) {
      return {
        isActive: true,
        satisfaction: 0.5,
        status: 'compatible',
        explanation: `Related finger jewellery category (${prodCatName}) to requested ${targetLabel}.`
      };
    }

    const neckwearKeys = ['necklace', 'chain', 'pendant'];
    const isNeckwearCompatible = neckwearKeys.includes(targetCategory) && neckwearKeys.includes(prodCatKey);
    if (isNeckwearCompatible) {
      return {
        isActive: true,
        satisfaction: 0.5,
        status: 'compatible',
        explanation: `Related neckwear category (${prodCatName}) to requested ${targetLabel}.`
      };
    }

    return {
      isActive: true,
      satisfaction: 0.0,
      status: 'miss',
      explanation: `Different jewellery category (${prodCatName} instead of requested ${targetLabel}).`
    };
  }

  /**
   * 3. Material Satisfaction Calculation:
   * Evaluates customer-facing options:
   * - gold (distinguishes solid gold karatage from gold-plated Gold-category finishes, and rejects gold-tone non-gold-core / vermeil items)
   * - silver (distinguishes solid 925 sterling silver from silver-plated finish, and rejects gold vermeil)
   * - platinum (distinct from silver; distinguishes solid 950 platinum from clad/bonded finishes)
   * - pearl (clearly notes plated alloy/brass accessories when present)
   * - diamond-stones (clearly notes plated or non-gold settings when present)
   */
  function calculateMaterialSatisfaction(targetMaterial, product) {
    if (!targetMaterial || targetMaterial === 'any') {
      return { isActive: false, satisfaction: 1.0, status: 'unspecified', explanation: 'All materials eligible.' };
    }

    const targetLabel = getDimensionLabel('materials', targetMaterial);
    const prodMaterial = product.materialDisplay || product.material || product.metal || 'Unspecified';
    const prodMaterialKeys = Array.isArray(product.materialKeys) ? product.materialKeys : [];
    const detailText = [
      product.purityKaratage,
      product.finishDisplay,
      product.finish,
      product.material,
      product.metal,
      product.materialDisplay
    ].filter(Boolean).join(' ');

    const hasPlatedTerms = /\b(plated|plating|vermeil|electroplated|gold[\s-]*filled|flash[\s-]*plated|clad|bonded|coat(?:ed|ing)?)\b/i.test(detailText) ||
                           /not\s+solid\s+gold|non[\s-]*gold/i.test(product.purityKaratage || '');
    const hasGoldToneTerm = /\bgold[\s-]*tone\b/i.test(detailText);
    const isPlatedProduct = product.isPlated === true || product.metalFamily === 'vermeil' || hasPlatedTerms;
    const isVermeilOrNonGoldCore = product.metalFamily === 'vermeil' ||
                                   product.isGoldToneNonGoldCore === true ||
                                   product.isGold === false ||
                                   !prodMaterialKeys.includes('gold');
    const isGoldCategoryPlated = !isVermeilOrNonGoldCore &&
                                 (product.isGoldPlatedFinish === true || (product.isGold === true && isPlatedProduct));
    const isSolidGold = !isPlatedProduct &&
                        !isGoldCategoryPlated &&
                        product.isSolidGold !== false &&
                        (product.isSolidGold === true ||
                         product.isGold === true ||
                         prodMaterialKeys.includes('gold') ||
                         product.metalFamily === 'gold-18k' ||
                         product.metalFamily === 'gold-14k' ||
                         product.metalFamily === 'gold-database');

    if (targetMaterial === 'gold') {
      if (isGoldCategoryPlated) {
        const platedDetail = product.purityKaratage || prodMaterial;
        return {
          isActive: true,
          satisfaction: 1.0,
          status: 'exact',
          explanation: `Matches Gold category via gold-plated finish (${platedDetail}) — plated over base metal, not solid gold.`
        };
      }
      if (isPlatedProduct && (hasGoldToneTerm || product.metalFamily === 'vermeil' || product.isGoldToneNonGoldCore === true || /\bgold\b/i.test(detailText)) || (isVermeilOrNonGoldCore && hasGoldToneTerm)) {
        const coreNote = prodMaterialKeys.includes('pearl')
          ? 'pearl jewellery with gold-tone/plated accessory on a non-gold core, not solid gold'
          : 'gold-tone/plated finish over a non-gold core, not solid gold';
        return {
          isActive: true,
          satisfaction: 0.0,
          status: 'miss',
          explanation: `Material is ${prodMaterial} (${coreNote}).`
        };
      }
      if (isSolidGold) {
        const solidLabel = product.solidGoldPurity || product.purityKaratage || prodMaterial;
        return {
          isActive: true,
          satisfaction: 1.0,
          status: 'exact',
          explanation: `Exact solid gold match: ${solidLabel}.`
        };
      }
      return {
        isActive: true,
        satisfaction: 0.0,
        status: 'miss',
        explanation: `Material is ${prodMaterial}, which does not match requested ${targetLabel}.`
      };
    }

    if (targetMaterial === 'silver') {
      const isSilver = prodMaterialKeys.includes('silver') || product.metalFamily === 'silver-925';
      const isGoldVermeil = product.metalFamily === 'vermeil' || isGoldCategoryPlated;
      if (isSilver && !isGoldVermeil) {
        if (isPlatedProduct) {
          return {
            isActive: true,
            satisfaction: 1.0,
            status: 'exact',
            explanation: `Matches Silver category via silver-plated finish (${product.purityKaratage || prodMaterial}) — plated over core, not solid 925 sterling silver.`
          };
        }
        return {
          isActive: true,
          satisfaction: 1.0,
          status: 'exact',
          explanation: `Exact solid 925 sterling silver match: ${product.purityKaratage || prodMaterial}.`
        };
      }
      return {
        isActive: true,
        satisfaction: 0.0,
        status: 'miss',
        explanation: `Material is ${prodMaterial}, which does not match requested ${targetLabel}.`
      };
    }

    if (targetMaterial === 'platinum') {
      const isPlatinum = prodMaterialKeys.includes('platinum') || product.metalFamily === 'platinum-950';
      if (isPlatinum) {
        if (isPlatedProduct || /\b(clad|bonded|sleeved)\b/i.test(detailText)) {
          return {
            isActive: true,
            satisfaction: 1.0,
            status: 'exact',
            explanation: `Matches Platinum category via platinum-clad/bonded finish (${product.purityKaratage || prodMaterial}) — not solid 950 platinum throughout.`
          };
        }
        return {
          isActive: true,
          satisfaction: 1.0,
          status: 'exact',
          explanation: `Exact solid 950 platinum match: ${product.purityKaratage || prodMaterial}.`
        };
      }
      return {
        isActive: true,
        satisfaction: 0.0,
        status: 'miss',
        explanation: `Material is ${prodMaterial}, which does not match requested ${targetLabel}.`
      };
    }

    if (targetMaterial === 'pearl') {
      if (prodMaterialKeys.includes('pearl')) {
        const pearlDetail = product.purityKaratage || prodMaterial;
        const suffix = isPlatedProduct ? ' — includes plated accessory on a non-gold core' : '';
        return {
          isActive: true,
          satisfaction: 1.0,
          status: 'exact',
          explanation: `Matches requested Pearl material (${pearlDetail})${suffix}.`
        };
      }
      return {
        isActive: true,
        satisfaction: 0.0,
        status: 'miss',
        explanation: `Material is ${prodMaterial}, which does not include ${targetLabel}.`
      };
    }

    if (targetMaterial === 'diamond-stones') {
      if (prodMaterialKeys.includes('diamond-stones')) {
        const stoneDetail = product.purityKaratage || prodMaterial;
        let settingNote = '';
        if (isGoldCategoryPlated) {
          settingNote = '; gold-plated base metal setting, not solid gold';
        } else if (isPlatedProduct || hasGoldToneTerm) {
          settingNote = '; plated/gold-tone non-gold setting';
        }
        return {
          isActive: true,
          satisfaction: 1.0,
          status: 'exact',
          explanation: `Includes stone detail (${stoneDetail}${settingNote}), matching ${targetLabel}.`
        };
      }
      return {
        isActive: true,
        satisfaction: 0.0,
        status: 'miss',
        explanation: `Material is ${prodMaterial}, which does not feature ${targetLabel}.`
      };
    }

    return {
      isActive: true,
      satisfaction: 0.0,
      status: 'miss',
      explanation: `Material is ${prodMaterial}, which does not match requested ${targetLabel}.`
    };
  }

  /**
   * 4. Outfit Compatibility Satisfaction Calculation:
   * Evaluates: casual (Casual (Jeans & Top)), ethnic (Ethnic Wear), party-western (Party Wear (Western)).
   */
  function calculateOutfitSatisfaction(targetOutfit, product) {
    if (!targetOutfit || targetOutfit === 'any') {
      return { isActive: false, satisfaction: 1.0, status: 'unspecified', explanation: 'All outfit pairings eligible.' };
    }

    const targetLabel = getDimensionLabel('outfits', targetOutfit);
    const prodOutfits = Array.isArray(product.outfitKeys) ? product.outfitKeys : [];
    const prodOutfitLabels = Array.isArray(product.outfitLabels) && product.outfitLabels.length > 0
      ? product.outfitLabels.join(', ')
      : prodOutfits.map(k => getDimensionLabel('outfits', k)).join(', ');

    if (prodOutfits.includes(targetOutfit)) {
      return {
        isActive: true,
        satisfaction: 1.0,
        status: 'exact',
        explanation: `Pairs well with ${targetLabel}${prodOutfitLabels ? ` (listed outfits: ${prodOutfitLabels})` : ''}.`
      };
    }

    return {
      isActive: true,
      satisfaction: 0.0,
      status: 'miss',
      explanation: `Listed outfit pairing (${prodOutfitLabels || 'Other'}) does not include ${targetLabel}.`
    };
  }

  /**
   * 5. Type Satisfaction Calculation:
   * Evaluates: daily (Daily Wear), work (Professional / Work),
   *            traditional-festive (Traditional / Festive), partywear (Partywear).
   */
  function calculateTypeSatisfaction(targetType, product) {
    if (!targetType || targetType === 'any') {
      return { isActive: false, satisfaction: 1.0, status: 'unspecified', explanation: 'All jewellery types eligible.' };
    }

    const targetLabel = getDimensionLabel('types', targetType);
    const prodTypes = Array.isArray(product.typeKeys) ? product.typeKeys : [];
    const prodTypeLabels = Array.isArray(product.typeLabels) && product.typeLabels.length > 0
      ? product.typeLabels.join(', ')
      : (product.occasion || 'Unspecified');

    if (prodTypes.includes(targetType)) {
      return {
        isActive: true,
        satisfaction: 1.0,
        status: 'exact',
        explanation: `Matches requested type (${targetLabel}); listed under ${prodTypeLabels}.`
      };
    }

    if (targetType === 'work' && prodTypes.includes('daily')) {
      return {
        isActive: true,
        satisfaction: 0.7,
        status: 'compatible',
        explanation: `Listed under Daily Wear (${prodTypeLabels}), which is partially compatible with Professional / Work.`
      };
    }

    if (targetType === 'daily' && prodTypes.includes('work')) {
      return {
        isActive: true,
        satisfaction: 0.6,
        status: 'compatible',
        explanation: `Listed under Professional / Work (${prodTypeLabels}), which is partially compatible with Daily Wear.`
      };
    }

    if (targetType === 'partywear' && (prodTypes.includes('work') || prodTypes.includes('traditional-festive'))) {
      return {
        isActive: true,
        satisfaction: 0.4,
        status: 'compatible',
        explanation: `Listed under ${prodTypeLabels}, which is partially compatible with Partywear.`
      };
    }

    if (targetType === 'traditional-festive' && prodTypes.includes('partywear')) {
      return {
        isActive: true,
        satisfaction: 0.4,
        status: 'compatible',
        explanation: `Listed under Partywear (${prodTypeLabels}), which is partially compatible with Traditional / Festive.`
      };
    }

    return {
      isActive: true,
      satisfaction: 0.0,
      status: 'miss',
      explanation: `Listed type (${prodTypeLabels}) does not match requested ${targetLabel}.`
    };
  }

  /**
   * Helper: Extracts clean preference values and priorities ('essential' | 'flexible').
   */
  function extractPreferenceInputs(userPreferences) {
    const defaultPriorities = {
      budget: 'flexible',
      category: 'flexible',
      material: 'flexible',
      outfit: 'flexible',
      type: 'flexible'
    };

    if (!userPreferences || typeof userPreferences !== 'object') {
      return {
        budgetMax: null,
        budgetMin: null,
        category: null,
        material: null,
        outfit: null,
        type: null,
        priorities: defaultPriorities
      };
    }

    const explicitPriorities = userPreferences.priorities && typeof userPreferences.priorities === 'object'
      ? userPreferences.priorities
      : {};

    let budgetMax = null;
    let budgetMin = null;
    let budgetPriority = explicitPriorities.budget;
    if (typeof userPreferences.budget === 'number') {
      budgetMax = userPreferences.budget > 0 ? userPreferences.budget : null;
    } else if (userPreferences.budget && typeof userPreferences.budget === 'object') {
      budgetMax = typeof userPreferences.budget.max === 'number' && userPreferences.budget.max > 0
        ? userPreferences.budget.max
        : null;
      budgetMin = typeof userPreferences.budget.min === 'number' && userPreferences.budget.min >= 0
        ? userPreferences.budget.min
        : null;
      if (userPreferences.budget.priority) {
        budgetPriority = userPreferences.budget.priority;
      }
    }

    const extractDim = (rawVal, fallbackKey) => {
      if (rawVal && typeof rawVal === 'object') {
        return {
          value: rawVal.value && rawVal.value !== 'any' ? rawVal.value : null,
          priority: normalizePriority(rawVal.priority || explicitPriorities[fallbackKey])
        };
      }
      return {
        value: rawVal && rawVal !== 'any' ? rawVal : null,
        priority: normalizePriority(explicitPriorities[fallbackKey])
      };
    };

    const catParsed = extractDim(userPreferences.category, 'category');
    const matParsed = extractDim(userPreferences.material !== undefined ? userPreferences.material : userPreferences.metal, 'material');
    const outfitParsed = extractDim(userPreferences.outfit, 'outfit');
    const typeParsed = extractDim(userPreferences.type !== undefined ? userPreferences.type : userPreferences.occasion, 'type');

    return {
      budgetMax,
      budgetMin,
      category: catParsed.value,
      material: matParsed.value,
      outfit: outfitParsed.value,
      type: typeParsed.value,
      priorities: {
        budget: normalizePriority(budgetPriority),
        category: catParsed.priority,
        material: matParsed.priority,
        outfit: outfitParsed.priority,
        type: typeParsed.priority
      }
    };
  }

  /**
   * Evaluates a single product against the active user preferences.
   */
  function evaluateProduct(userPreferences, product) {
    const inputs = extractPreferenceInputs(userPreferences);

    const budgetRes = calculateBudgetSatisfaction(inputs.budgetMax, inputs.budgetMin, product.price);
    const categoryRes = calculateCategorySatisfaction(inputs.category, product);
    const materialRes = calculateMaterialSatisfaction(inputs.material, product);
    const outfitRes = calculateOutfitSatisfaction(inputs.outfit, product);
    const typeRes = calculateTypeSatisfaction(inputs.type, product);

    const prodOutfitDisplay = Array.isArray(product.outfitLabels) && product.outfitLabels.length > 0
      ? product.outfitLabels.join(', ')
      : 'Any';
    const prodTypeDisplay = Array.isArray(product.typeLabels) && product.typeLabels.length > 0
      ? product.typeLabels.join(', ')
      : (product.occasion || 'Unspecified');

    const evaluations = [
      { key: 'budget', label: 'Budget', weight: CRITERIA_WEIGHTS.budget, priority: inputs.priorities.budget, res: budgetRes, userValue: inputs.budgetMax ? `Up to ₹${inputs.budgetMax.toLocaleString('en-IN')}` : 'Any', productValue: product.priceFormatted },
      { key: 'category', label: 'Category', weight: CRITERIA_WEIGHTS.category, priority: inputs.priorities.category, res: categoryRes, userValue: getDimensionLabel('categories', inputs.category) || 'Any', productValue: product.category },
      { key: 'material', label: 'Material', weight: CRITERIA_WEIGHTS.material, priority: inputs.priorities.material, res: materialRes, userValue: getDimensionLabel('materials', inputs.material) || 'Any', productValue: product.materialSummary || product.materialDisplay || product.material || product.metal },
      { key: 'outfit', label: 'Outfit', weight: CRITERIA_WEIGHTS.outfit, priority: inputs.priorities.outfit, res: outfitRes, userValue: getDimensionLabel('outfits', inputs.outfit) || 'Any', productValue: prodOutfitDisplay },
      { key: 'type', label: 'Type', weight: CRITERIA_WEIGHTS.type, priority: inputs.priorities.type, res: typeRes, userValue: getDimensionLabel('types', inputs.type) || 'Any', productValue: prodTypeDisplay }
    ];

    const activeCriteria = evaluations.filter(e => e.res.isActive);
    const satisfiedPreferences = [];
    const partiallySatisfiedPreferences = [];
    const unsatisfiedPreferences = [];
    const violatedEssentialCriteria = [];
    const criteriaBreakdown = [];

    let totalActiveWeight = 0;
    let totalPointsEarned = 0;

    activeCriteria.forEach(item => {
      const { key, label, weight, priority, res, userValue, productValue } = item;
      totalActiveWeight += weight;
      const points = weight * res.satisfaction;
      totalPointsEarned += points;

      criteriaBreakdown.push({
        criterion: key,
        label,
        weight,
        priority,
        satisfaction: res.satisfaction,
        pointsEarned: Math.round(points * 10) / 10,
        userValue,
        productValue,
        explanation: res.explanation
      });

      if (res.satisfaction >= 1.0) {
        satisfiedPreferences.push({ criterion: key, label, priority, userValue, productValue, explanation: res.explanation });
      } else if (res.satisfaction > 0.0) {
        partiallySatisfiedPreferences.push({ criterion: key, label, priority, satisfaction: res.satisfaction, userValue, productValue, explanation: res.explanation });
      } else {
        unsatisfiedPreferences.push({ criterion: key, label, priority, userValue, productValue, explanation: res.explanation });
      }

      if (priority === 'essential' && res.satisfaction < 1.0) {
        violatedEssentialCriteria.push({
          criterion: key,
          label,
          userValue,
          productValue,
          explanation: res.explanation
        });
      }
    });

    const excludedByEssential = violatedEssentialCriteria.length > 0;
    let matchScore = null;
    let matchTier = 'catalogue';
    let tierLabel = 'Catalogue Item';
    let scoreExplanation = '';

    if (totalActiveWeight > 0) {
      matchScore = Math.round((totalPointsEarned / totalActiveWeight) * 1000) / 10;

      const isAllFullySatisfied = activeCriteria.every(c => c.res.satisfaction >= 1.0);
      if (excludedByEssential) {
        matchTier = 'excluded';
        tierLabel = 'Excluded (Essential Mismatch)';
        scoreExplanation = `${matchScore}% overall score, but excluded because an Essential requirement (${violatedEssentialCriteria.map(v => v.label).join(', ')}) was not met.`;
      } else if (isAllFullySatisfied && matchScore >= CLASSIFICATION_THRESHOLDS.EXACT_SCORE) {
        matchTier = 'exact';
        tierLabel = 'Exact Match';
        scoreExplanation = `100% Satisfaction across all ${activeCriteria.length} active preferences.`;
      } else if (matchScore >= CLASSIFICATION_THRESHOLDS.CLOSE_SCORE) {
        matchTier = 'close';
        tierLabel = 'Close Match';
        scoreExplanation = `${matchScore}% Preference Satisfaction across ${activeCriteria.length} active criteria with minor trade-offs.`;
      } else {
        matchTier = 'alternative';
        tierLabel = 'Alternative';
        scoreExplanation = `${matchScore}% Preference Satisfaction. Relevant alternative with preference trade-offs.`;
      }
    } else {
      matchScore = null;
      matchTier = 'catalogue';
      tierLabel = 'Catalogue Item';
      scoreExplanation = 'Standard catalogue presentation (no active personal preferences specified).';
    }

    let rankingRationale = '';
    if (totalActiveWeight === 0) {
      rankingRationale = 'Standard catalogue display ordered by price ascending.';
    } else if (excludedByEssential) {
      rankingRationale = `Excluded by Essential constraint on ${violatedEssentialCriteria.map(v => v.label).join(', ')}: ${violatedEssentialCriteria[0].explanation}`;
    } else if (matchTier === 'exact') {
      const criteriaList = satisfiedPreferences.map(s => s.label).join(', ');
      rankingRationale = `Fully satisfies all ${satisfiedPreferences.length} active preferences (${criteriaList}).`;
    } else if (matchTier === 'close') {
      const satisfiedList = satisfiedPreferences.map(s => s.label).join(' and ');
      const compromises = partiallySatisfiedPreferences.concat(unsatisfiedPreferences).map(c => c.label).join(', ');
      rankingRationale = `Strong match on ${satisfiedList || 'core criteria'}, with trade-offs on ${compromises || 'secondary attributes'}.`;
    } else {
      const primaryTradeOff = unsatisfiedPreferences[0]
        ? unsatisfiedPreferences[0].explanation
        : (partiallySatisfiedPreferences[0] ? partiallySatisfiedPreferences[0].explanation : 'Multiple criteria trade-offs.');
      rankingRationale = `Alternative option: ${primaryTradeOff}`;
    }

    return {
      product,
      rank: null,
      rankExplanation: '',
      matchScore,
      matchTier,
      tierLabel,
      scoreExplanation,
      excludedByEssential,
      violatedEssentialCriteria,
      totalActiveWeight,
      totalPointsEarned: Math.round(totalPointsEarned * 10) / 10,
      activePreferencesCount: activeCriteria.length,
      satisfiedPreferences,
      partiallySatisfiedPreferences,
      unsatisfiedPreferences,
      budgetDifference: budgetRes.isActive ? {
        withinBudget: budgetRes.withinBudget,
        diff: budgetRes.diff,
        formattedDiff: budgetRes.formattedDiff,
        overrunPercent: budgetRes.overrunPercent,
        isBelowMin: budgetRes.isBelowMin
      } : null,
      rankingRationale,
      criteriaBreakdown
    };
  }

  function buildRankExplanation(evaluations, index, hasActivePreferences, tierPriority) {
    const current = evaluations[index];
    const rank = index + 1;

    if (!hasActivePreferences) {
      if (index === 0) {
        const next = evaluations[1];
        if (next && current.product.price === next.product.price) {
          return `Ranked #1 in price-ascending catalogue order (${current.product.priceFormatted}), placed ahead of equal-priced ${next.product.name} via alphabetical ordering.`;
        }
        return `Ranked #1 in price-ascending catalogue order (${current.product.priceFormatted}) with no active preferences.`;
      }

      const prev = evaluations[index - 1];
      if (current.product.price > prev.product.price) {
        return `Ranked #${rank}: Higher price (${current.product.priceFormatted}) than #${index} (${prev.product.name}, ${prev.product.priceFormatted}) in price-ascending order.`;
      }
      return `Ranked #${rank}: Equal price (${current.product.priceFormatted}) to #${index} (${prev.product.name}), ordered alphabetically by name.`;
    }

    if (index === 0) {
      const next = evaluations[1];
      if (
        next &&
        tierPriority[next.matchTier] === tierPriority[current.matchTier] &&
        next.matchScore === current.matchScore
      ) {
        if (current.product.price < next.product.price) {
          return `Ranked #1 with higher preference satisfaction (${current.matchScore}%), placed ahead of equal-scoring #2 (${next.product.name}) due to lower price (${current.product.priceFormatted} vs ${next.product.priceFormatted}).`;
        }
        return `Ranked #1 with higher preference satisfaction (${current.matchScore}%), placed ahead of equal-scoring and equal-priced #2 (${next.product.name}) via alphabetical ordering.`;
      }
      return `Ranked #1 with higher preference satisfaction (${current.matchScore}%) than all remaining eligible items.`;
    }

    const prev = evaluations[index - 1];
    const isLowerSatisfaction =
      tierPriority[current.matchTier] < tierPriority[prev.matchTier] ||
      current.matchScore < prev.matchScore;

    if (isLowerSatisfaction) {
      return `Ranked #${rank}: Lower score (${current.matchScore}%) than preceding product #${index} (${prev.product.name}, ${prev.matchScore}%).`;
    }

    if (current.product.price > prev.product.price) {
      return `Ranked #${rank}: Equal score (${current.matchScore}%) to #${index} (${prev.product.name}), but higher price (${current.product.priceFormatted} vs ${prev.product.priceFormatted}).`;
    }

    return `Ranked #${rank}: Equal score (${current.matchScore}%) and equal price (${current.product.priceFormatted}) to #${index} (${prev.product.name}), ordered alphabetically.`;
  }

  /**
   * Evaluates the entire product catalogue and separates Essential-compliant picks
   * from Essential-violating exclusions deterministically.
   */
  function evaluateCatalogue(userPreferences, catalogue) {
    const items = Array.isArray(catalogue) ? catalogue : [];
    const allEvaluations = items.map(product => evaluateProduct(userPreferences, product));

    const inputs = extractPreferenceInputs(userPreferences);
    const hasActivePreferences = inputs.budgetMax !== null ||
                                 inputs.category !== null ||
                                 inputs.material !== null ||
                                 inputs.outfit !== null ||
                                 inputs.type !== null;

    const tierPriority = { exact: 3, close: 2, alternative: 1, catalogue: 0, excluded: -1 };

    const eligible = allEvaluations.filter(e => !e.excludedByEssential);
    const excluded = allEvaluations.filter(e => e.excludedByEssential);

    const compareEvaluations = (a, b) => {
      if (hasActivePreferences) {
        const tierDiff = tierPriority[b.matchTier] - tierPriority[a.matchTier];
        if (tierDiff !== 0) return tierDiff;
      }

      const scoreA = a.matchScore !== null ? a.matchScore : 0;
      const scoreB = b.matchScore !== null ? b.matchScore : 0;
      if (scoreB !== scoreA) {
        return scoreB - scoreA;
      }

      if (a.product.price !== b.product.price) {
        return a.product.price - b.product.price;
      }

      return a.product.name.localeCompare(b.product.name);
    };

    eligible.sort(compareEvaluations);
    excluded.sort(compareEvaluations);

    for (let i = 0; i < eligible.length; i++) {
      eligible[i].rank = i + 1;
      eligible[i].rankExplanation = buildRankExplanation(eligible, i, hasActivePreferences, tierPriority);
    }

    for (let i = 0; i < excluded.length; i++) {
      excluded[i].rank = i + 1;
      excluded[i].rankExplanation = `Excluded #${i + 1}: Violated Essential ${excluded[i].violatedEssentialCriteria.map(v => v.label).join(', ')} constraint (${excluded[i].matchScore}% overall score).`;
    }

    const activeSummary = [];
    if (inputs.budgetMax !== null) {
      activeSummary.push({ criterion: 'budget', label: 'Budget', value: `Up to ₹${inputs.budgetMax.toLocaleString('en-IN')}`, weight: CRITERIA_WEIGHTS.budget, priority: inputs.priorities.budget });
    }
    if (inputs.category !== null) {
      activeSummary.push({ criterion: 'category', label: 'Category', value: getDimensionLabel('categories', inputs.category), weight: CRITERIA_WEIGHTS.category, priority: inputs.priorities.category });
    }
    if (inputs.material !== null) {
      activeSummary.push({ criterion: 'material', label: 'Material', value: getDimensionLabel('materials', inputs.material), weight: CRITERIA_WEIGHTS.material, priority: inputs.priorities.material });
    }
    if (inputs.outfit !== null) {
      activeSummary.push({ criterion: 'outfit', label: 'Outfit', value: getDimensionLabel('outfits', inputs.outfit), weight: CRITERIA_WEIGHTS.outfit, priority: inputs.priorities.outfit });
    }
    if (inputs.type !== null) {
      activeSummary.push({ criterion: 'type', label: 'Type', value: getDimensionLabel('types', inputs.type), weight: CRITERIA_WEIGHTS.type, priority: inputs.priorities.type });
    }

    const tierCounts = {
      exact: eligible.filter(e => e.matchTier === 'exact').length,
      close: eligible.filter(e => e.matchTier === 'close').length,
      alternative: eligible.filter(e => e.matchTier === 'alternative').length,
      catalogue: eligible.filter(e => e.matchTier === 'catalogue').length,
      excluded: excluded.length
    };

    const hasEssentialConstraints = activeSummary.some(s => s.priority === 'essential');

    return {
      timestamp: new Date().toISOString(),
      totalEvaluated: items.length,
      eligibleCount: eligible.length,
      excludedCount: excluded.length,
      hasActivePreferences,
      hasEssentialConstraints,
      activePreferencesSummary: activeSummary,
      activeCriteriaCount: activeSummary.length,
      tierCounts,
      rankedRecommendations: eligible,
      excludedRecommendations: excluded
    };
  }

  return {
    CRITERIA_WEIGHTS,
    CLASSIFICATION_THRESHOLDS,
    DIMENSION_NAMES,
    evaluateProduct,
    evaluateCatalogue,
    calculateBudgetSatisfaction,
    calculateCategorySatisfaction,
    calculateMaterialSatisfaction,
    calculateOutfitSatisfaction,
    calculateTypeSatisfaction,
    extractPreferenceInputs
  };
})();

if (typeof module !== 'undefined' && module.exports) {
  module.exports = RecommendationEngine;
}
if (typeof window !== 'undefined') {
  window.RecommendationEngine = RecommendationEngine;
}
