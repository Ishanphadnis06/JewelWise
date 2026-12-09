/**
 * JewelWise - Local Batch Product Image Generator
 *
 * Reads ./image-manifest.json and generates any missing 1:1 product photos into
 * frontend/assets/products/ using the Google Gemini Image API (GEMINI_API_KEY).
 *
 * Usage:
 *   GEMINI_API_KEY="your-key" node frontend/assets/products/generate-catalogue-images.mjs
 *
 * Optional flags:
 *   --force       Regenerate even if the image file already exists on disk
 *   --limit=10    Process at most N missing images in this run
 */

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const MANIFEST_PATH = path.join(__dirname, "image-manifest.json");
const API_KEY = process.env.GEMINI_API_KEY;
const MODEL = process.env.JEWELWISE_IMAGE_MODEL || "gemini-2.5-flash-image";

const args = process.argv.slice(2);
const force = args.includes("--force");
const limitArg = args.find(a => a.startsWith("--limit="));
const limit = limitArg ? Number(limitArg.split("=")[1]) : Infinity;

if (!API_KEY) {
  console.error("ERROR: Missing GEMINI_API_KEY environment variable.");
  console.error("Run: GEMINI_API_KEY=\"your_api_key\" node frontend/assets/products/generate-catalogue-images.mjs");
  process.exit(1);
}

const manifest = JSON.parse(fs.readFileSync(MANIFEST_PATH, "utf8"));
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));

async function generateOne(product) {
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${MODEL}:generateContent?key=${encodeURIComponent(API_KEY)}`;
  const body = {
    contents: [{ parts: [{ text: product.imagePrompt }] }],
    generationConfig: {
      responseModalities: ["IMAGE"],
      imageConfig: { aspectRatio: "1:1" }
    }
  };

  const response = await fetch(endpoint, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body)
  });

  if (!response.ok) {
    const errText = await response.text();
    throw new Error(`HTTP ${response.status}: ${errText}`);
  }

  const payload = await response.json();
  const parts = payload?.candidates?.[0]?.content?.parts || [];
  const imagePart = parts.find(p => p.inlineData?.data);
  if (!imagePart) {
    throw new Error("No inline image data returned in Gemini response.");
  }
  return Buffer.from(imagePart.inlineData.data, "base64");
}

async function main() {
  let processed = 0;
  let generated = 0;
  let skipped = 0;
  let failed = 0;

  for (const product of manifest.products) {
    const outPath = path.join(__dirname, product.imageFilename);
    if (!force && fs.existsSync(outPath) && fs.statSync(outPath).size > 0) {
      skipped++;
      continue;
    }
    if (processed >= limit) {
      break;
    }
    processed++;
    console.log(`[${product.productId}] Generating ${product.imageFilename} (${product.name})...`);
    try {
      const buffer = await generateOne(product);
      fs.writeFileSync(outPath, buffer);
      generated++;
      console.log(`  Saved ${outPath} (${buffer.length} bytes)`);
    } catch (err) {
      failed++;
      console.error(`  Failed ${product.productId}: ${err.message}`);
    }
    await sleep(1200);
  }

  console.log(`\nDone. Existing/skipped: ${skipped}, Generated: ${generated}, Failed: ${failed}`);
}

main().catch(err => {
  console.error(err);
  process.exit(1);
});
