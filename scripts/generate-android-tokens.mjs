#!/usr/bin/env node
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const rootDir = path.resolve(__dirname, "..");
const tokensPath = path.join(rootDir, "design-system", "tokens.json");
const outPath = path.join(
  rootDir,
  "app",
  "src",
  "main",
  "java",
  "com",
  "aether",
  "ledger",
  "ui",
  "theme",
  "GeneratedTokens.kt"
);

const tokens = JSON.parse(fs.readFileSync(tokensPath, "utf8"));

function hexToComposeColor(hex) {
  const clean = hex.replace("#", "").toUpperCase();
  if (clean.length !== 6) {
    throw new Error(`Expected 6-char hex color, got: ${hex}`);
  }
  return `Color(0xFF${clean})`;
}

function toEnumName(id) {
  return id.toUpperCase().replace(/-/g, "_");
}

function toPropName(id) {
  return id.replace(/-([a-z])/g, (_, ch) => ch.toUpperCase());
}

const themeEntries = Object.entries(tokens.themes);

const lines = [];
lines.push("// GENERATED FILE — DO NOT EDIT MANUALLY.");
lines.push("// Source: design-system/tokens.json");
lines.push("// Regenerate with: node scripts/generate-android-tokens.mjs");
lines.push("");
lines.push("package com.aether.ledger.ui.theme");
lines.push("");
lines.push("import androidx.compose.runtime.Immutable");
lines.push("import androidx.compose.ui.graphics.Color");
lines.push("");
lines.push("enum class LedgerThemeId(val storageKey: String, val label: String, val isDark: Boolean) {");
themeEntries.forEach(([id, t], idx) => {
  const comma = idx === themeEntries.length - 1 ? ";" : ",";
  lines.push(`    ${toEnumName(id)}("${id}", "${t.label}", ${t.mode === "dark"})${comma}`);
});
lines.push("");
lines.push("    companion object {");
lines.push(`        val DEFAULT: LedgerThemeId = ${toEnumName(tokens.meta.defaultTheme)}`);
lines.push("        fun fromKey(key: String?): LedgerThemeId = entries.firstOrNull { it.storageKey == key } ?: DEFAULT");
lines.push("    }");
lines.push("}");
lines.push("");
lines.push("@Immutable");
lines.push("data class LedgerPalette(");
lines.push("    val isDark: Boolean,");
lines.push("    val bg: Color,");
lines.push("    val surface: Color,");
lines.push("    val surfaceElevated: Color,");
lines.push("    val surfaceWell: Color,");
lines.push("    val border: Color,");
lines.push("    val text: Color,");
lines.push("    val textSecondary: Color,");
lines.push("    val muted: Color,");
lines.push("    val accent: Color,");
lines.push("    val onAccent: Color,");
lines.push("    val gold: Color,");
lines.push("    val inflow: Color,");
lines.push("    val outflow: Color,");
lines.push("    val lent: Color,");
lines.push("    val borrowed: Color,");
lines.push("    val transfer: Color,");
lines.push("    val goal: Color,");
lines.push(")");
lines.push("");
lines.push("object GeneratedTokens {");

for (const [id, t] of themeEntries) {
  lines.push(`    val ${toPropName(id)} = LedgerPalette(`);
  lines.push(`        isDark = ${t.mode === "dark"},`);
  for (const key of [
    "bg",
    "surface",
    "surfaceElevated",
    "surfaceWell",
    "border",
    "text",
    "textSecondary",
    "muted",
    "accent",
    "onAccent",
    "gold",
    "inflow",
    "outflow",
    "lent",
    "borrowed",
    "transfer",
    "goal",
  ]) {
    lines.push(`        ${key} = ${hexToComposeColor(t[key])},`);
  }
  lines.push("    )");
  lines.push("");
}

lines.push("    fun paletteFor(themeId: LedgerThemeId): LedgerPalette = when (themeId) {");
for (const [id] of themeEntries) {
  lines.push(`        LedgerThemeId.${toEnumName(id)} -> ${toPropName(id)}`);
}
lines.push("    }");
lines.push("}");
lines.push("");

fs.mkdirSync(path.dirname(outPath), { recursive: true });
fs.writeFileSync(outPath, lines.join("\n"), "utf8");
console.log(`Generated ${outPath} (${themeEntries.length} themes)`);
