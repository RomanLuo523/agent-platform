#!/usr/bin/env node
/**
 * i18n 防漏门禁（S2 §3.5）：扫描 $t(...) 字面引用、模板前缀引用与 *Key 动态引用，
 * 与 zh-CN / en-US 语言包全量比对，双向校验。
 *   缺 key   → 错误，exit 1
 *   未使用 key → 警告，exit 0（--strict 时也算失败）
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(import.meta.dirname, '..');
const SRC = path.join(ROOT, 'apps/langchat/src');
const LOCALE_DIRS = [
  path.join(SRC, 'locales/langs'),
  path.join(ROOT, 'packages/locales/src/langs'),
];
const STRICT = process.argv.includes('--strict');

function flatten(obj, prefix, out) {
  for (const [key, value] of Object.entries(obj)) {
    const full = prefix ? `${prefix}.${key}` : key;
    if (value && typeof value === 'object') {
      flatten(value, full, out);
    } else {
      out.add(full);
    }
  }
}

function collectLocaleKeys(dir) {
  const keys = new Set();
  if (!fs.existsSync(dir)) return keys;
  for (const entry of fs.readdirSync(dir, { recursive: false })) {
    const full = path.join(dir, entry);
    if (!entry.endsWith('.json')) continue;
    const ns = path.basename(entry, '.json');
    try {
      flatten(JSON.parse(fs.readFileSync(full, 'utf8')), ns, keys);
    } catch (error) {
      console.error(`[i18n-check] 解析失败: ${full}: ${error.message}`);
      process.exitCode = 1;
    }
  }
  return keys;
}

const zhKeys = collectLocaleKeys(path.join(LOCALE_DIRS[0], 'zh-CN'));
const enKeys = collectLocaleKeys(path.join(LOCALE_DIRS[0], 'en-US'));
// 框架层语言包并入已知 key，避免误报（视图可能引用 preferences.* 等）
for (const dir of LOCALE_DIRS.slice(1)) {
  for (const lang of ['zh-CN', 'en-US']) {
    const keys = collectLocaleKeys(path.join(dir, lang));
    for (const key of keys) (lang === 'zh-CN' ? zhKeys : enKeys).add(key);
  }
}

function walk(dir, files = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name === 'locales' && dir === SRC) continue;
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      walk(full, files);
    } else if (/\.(vue|ts)$/.test(entry.name) && !entry.name.endsWith('.d.ts')) {
      files.push(full);
    }
  }
  return files;
}

const sourceFiles = walk(SRC);
const used = new Set();
const prefixes = new Set();
const dynamicExprs = [];
const allKeys = new Set([...zhKeys, ...enKeys]);
const namespaces = new Set(
  [...allKeys].map((key) => key.split('.')[0]).filter(Boolean),
);

for (const file of sourceFiles) {
  const content = fs.readFileSync(file, 'utf8');
  // 1. 字面引用：$t('a.b.c') / $t("a.b.c")
  for (const match of content.matchAll(/\$t\(\s*(['"])([^'"`]+?)\1/g)) {
    used.add(match[2]);
  }
  // 2. 模板前缀：$t(`workflow.list.status.${x}`) → 该前缀下所有 key 视为已用
  for (const match of content.matchAll(/\$t\(\s*`([^`$]+?)\$\{/g)) {
    prefixes.add(match[1]);
  }
  // 3. 动态属性：$t(mode.titleKey) → 记录表达式
  for (const match of content.matchAll(/\$t\(\s*([a-zA-Z_$][\w.$]*)\s*\)/g)) {
    dynamicExprs.push(match[1]);
  }
  // *Key: 'a.b.c' 常量定义 → 视为已用；仅收"形如 i18n key 且命名空间已知"的值，
  // 排除 fieldKey: 'value' 这类数据字段名
  for (const match of content.matchAll(/\b[\w]+Key\s*:\s*(['"])([^'"`]+?)\1/g)) {
    const value = match[2];
    const ns = value.split('.')[0];
    if (value.includes('.') && namespaces.has(ns)) {
      used.add(value);
    }
  }
}

// 无命名空间、含插值通配的"引用"不参与缺 key 比对
for (const key of [...used]) {
  if (key.includes('*') || key.includes('${') || !key.includes('.')) {
    used.delete(key);
  }
}
for (const prefix of prefixes) {
  for (const key of allKeys) {
    if (key.startsWith(prefix)) used.add(key);
  }
}

const missingZh = [];
const missingEn = [];
for (const key of used) {
  if (!zhKeys.has(key)) missingZh.push(key);
  if (!enKeys.has(key)) missingEn.push(key);
}

const unused = [...zhKeys].filter((key) => !used.has(key));

// zh/en 定义对称性（只查应用语言包；不对称 = 引用后必缺一侧）
const appZh = collectLocaleKeys(path.join(LOCALE_DIRS[0], 'zh-CN'));
const appEn = collectLocaleKeys(path.join(LOCALE_DIRS[0], 'en-US'));
const enMissingDefs = [...appZh].filter((key) => !appEn.has(key));
const zhMissingDefs = [...appEn].filter((key) => !appZh.has(key));
const asymCount = enMissingDefs.length + zhMissingDefs.length;
if (asymCount) {
  const label = `⚠ zh/en 语言包定义不对称（${asymCount} 个）`;
  if (STRICT) {
    console.error(`✖ ${label}:`);
    process.exitCode = 1;
  } else {
    console.log(`${label}:`);
    for (const key of enMissingDefs.slice(0, 15)) console.log(`  - en 缺: ${key}`);
    for (const key of zhMissingDefs.slice(0, 15)) console.log(`  - zh 缺: ${key}`);
  }
}

if (missingZh.length || missingEn.length) {
  if (missingZh.length) {
    console.error(`✖ zh-CN 缺少 ${missingZh.length} 个 key:`);
    for (const key of missingZh.sort()) console.error(`  - ${key}`);
  }
  if (missingEn.length) {
    console.error(`✖ en-US 缺少 ${missingEn.length} 个 key:`);
    for (const key of missingEn.sort()) console.error(`  - ${key}`);
  }
  process.exitCode = 1;
}

if (unused.length) {
  const label = `⚠ zh-CN 未被引用的 key（${unused.length} 个）`;
  if (STRICT) {
    console.error(`✖ ${label}:`);
    process.exitCode = 1;
  } else {
    console.log(`${label}:`);
  }
  for (const key of unused.sort().slice(0, 30)) console.log(`  - ${key}`);
  if (unused.length > 30) console.log(`  ... 等共 ${unused.length} 个`);
}

if (!process.exitCode) {
  console.log(
    `✔ i18n 校验通过：${sourceFiles.length} 个源文件，引用 ${used.size} 个 key，zh ${zhKeys.size} / en ${enKeys.size} 个定义${dynamicExprs.length ? `，动态引用 ${dynamicExprs.length} 处（经 *Key 常量覆盖）` : ''}`,
  );
}
