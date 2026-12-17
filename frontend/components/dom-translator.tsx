'use client';

import { useEffect } from 'react';
import { translateUiText, type Lang } from '@/lib/i18n/translate';

type TextState = { orig: string; last: string };
type AttrState = { orig: string; last: string };

const SKIP_TAGS = new Set(['SCRIPT', 'STYLE', 'NOSCRIPT', 'TEXTAREA', 'CODE', 'PRE', 'SVG', 'CANVAS', 'IFRAME']);
const TRANSLATABLE_ATTRS = ['placeholder', 'title', 'aria-label', 'alt'] as const;

// Weak maps survive effect re-runs (language switches) without keeping detached nodes alive.
const textStates = new WeakMap<Text, TextState>();
const attrStates = new WeakMap<Element, Map<string, AttrState>>();
let documentTitleOrig: string | null = null;
let documentTitleLast: string | null = null;

function isSkipped(el: Element | null): boolean {
  let cur: Element | null = el;
  while (cur) {
    if (SKIP_TAGS.has(cur.tagName.toUpperCase())) return true;
    if (cur.hasAttribute('data-no-i18n') || cur.getAttribute('contenteditable') === 'true') return true;
    cur = cur.parentElement;
  }
  return false;
}

function sourceOfText(node: Text): string {
  const current = node.nodeValue ?? '';
  const st = textStates.get(node);
  return st && current === st.last ? st.orig : current;
}

function setText(node: Text, value: string, orig: string, last: string) {
  if (node.nodeValue !== value) node.nodeValue = value;
  textStates.set(node, { orig, last });
}

function translateTextNode(node: Text, lang: Lang) {
  const current = node.nodeValue ?? '';
  const st = textStates.get(node);
  const orig = st && current === st.last ? st.orig : current;
  if (lang === 'en') {
    if (st && current !== st.orig) node.nodeValue = st.orig;
    return;
  }
  const translated = translateUiText(orig, lang);
  if (translated !== orig) {
    setText(node, translated, orig, translated);
  } else if (st && current === st.last && current !== orig) {
    // Dictionary no longer knows this phrase: restore the English source.
    node.nodeValue = orig;
    textStates.delete(node);
  }
}

/** Handles elements whose children are all text nodes (e.g. `{count} records`), so interpolated sentences translate as one unit. */
function tryTranslateTextOnlyElement(el: Element, lang: Lang): boolean {
  const kids = Array.from(el.childNodes);
  if (kids.length < 2 || !kids.every((n) => n.nodeType === Node.TEXT_NODE)) return false;
  const nodes = kids as Text[];
  const origParts = nodes.map(sourceOfText);
  const joined = origParts.join('');
  const normalized = joined.replace(/\s+/g, ' ').trim();
  if (!normalized) return false;

  if (lang === 'en') {
    nodes.forEach((n, i) => {
      const st = textStates.get(n);
      if (st) {
        if (n.nodeValue !== st.orig) n.nodeValue = st.orig;
        textStates.delete(n);
      }
    });
    return true;
  }

  const translated = translateUiText(normalized, lang);
  if (translated === normalized) return false;

  const firstIdx = origParts.findIndex((p) => p.trim().length > 0);
  if (firstIdx < 0) return false;
  const lead = /^(\s*)/.exec(origParts[firstIdx])?.[1] ?? '';
  const trail = /\s*$/.exec(origParts[origParts.length - 1])?.[0] ?? '';
  nodes.forEach((n, i) => {
    const next = i === firstIdx ? lead + translated + trail : '';
    const orig = origParts[i];
    if (n.nodeValue !== next) n.nodeValue = next;
    textStates.set(n, { orig, last: next });
  });
  return true;
}

function translateAttributes(el: Element, lang: Lang) {
  let map = attrStates.get(el);
  for (const name of TRANSLATABLE_ATTRS) {
    if (!el.hasAttribute(name)) continue;
    const current = el.getAttribute(name) ?? '';
    const st = map?.get(name);
    const orig = st && current === st.last ? st.orig : current;
    if (lang === 'en') {
      if (st && current !== st.orig) el.setAttribute(name, st.orig);
      continue;
    }
    const translated = translateUiText(orig, lang);
    if (translated !== orig) {
      if (translated !== current) el.setAttribute(name, translated);
      if (!map) {
        map = new Map<string, AttrState>();
        attrStates.set(el, map);
      }
      map.set(name, { orig, last: translated });
    }
  }
}

function processElement(el: Element, lang: Lang) {
  if (isSkipped(el)) return;
  translateAttributes(el, lang);
  if (tryTranslateTextOnlyElement(el, lang)) return;
  for (const node of Array.from(el.childNodes)) {
    if (node.nodeType === Node.TEXT_NODE) translateTextNode(node as Text, lang);
    else if (node.nodeType === Node.ELEMENT_NODE) processElement(node as Element, lang);
  }
}

function applyTitle(lang: Lang) {
  const current = document.title;
  if (documentTitleOrig === null || current !== documentTitleLast) documentTitleOrig = current;
  const next = lang === 'bn' ? translateUiText(documentTitleOrig, lang) : documentTitleOrig;
  // Only write when the title actually changes, otherwise the head observer would re-trigger forever.
  if (document.title !== next) document.title = next;
  documentTitleLast = next;
}

/**
 * Runtime localization layer for the whole interface. It translates visible text nodes and
 * translatable attributes using the centralized dictionary, keeps React-managed text updates
 * translated, and restores the original English when switching back to English.
 */
export function DomTranslator({ lang }: { lang: Lang }) {
  useEffect(() => {
    if (typeof document === 'undefined' || !document.body) return;
    let active = true;
    const pending = new Set<Node>();
    let scheduled = false;

    const flush = () => {
      scheduled = false;
      const roots = Array.from(pending);
      pending.clear();
      if (!active) return;
      for (const root of roots) {
        if (root.nodeType === Node.TEXT_NODE) {
          const parent = (root as Text).parentElement;
          if (parent && parent.isConnected) {
            if (!isSkipped(parent) && !tryTranslateTextOnlyElement(parent, lang)) translateTextNode(root as Text, lang);
          }
        } else if (root.nodeType === Node.ELEMENT_NODE) {
          const el = root as Element;
          if (el.isConnected) processElement(el, lang);
        } else if (root.nodeType === Node.DOCUMENT_FRAGMENT_NODE) {
          for (const child of Array.from(root.childNodes)) {
            if (child.nodeType === Node.ELEMENT_NODE && (child as Element).isConnected) processElement(child as Element, lang);
            else if (child.nodeType === Node.TEXT_NODE) {
              const parent = (child as Text).parentElement;
              if (parent && parent.isConnected && !isSkipped(parent)) translateTextNode(child as Text, lang);
            }
          }
        }
      }
    };

    const queue = (node: Node | null) => {
      if (!node) return;
      pending.add(node);
      if (!scheduled) {
        scheduled = true;
        queueMicrotask(flush);
      }
    };

    processElement(document.body, lang);
    applyTitle(lang);

    const observer = new MutationObserver((mutations) => {
      if (!active) return;
      for (const mutation of mutations) {
        if (mutation.type === 'characterData') {
          const parent = (mutation.target as Node).parentElement;
          if (parent) queue(parent);
        } else if (mutation.type === 'attributes') {
          if (mutation.target.nodeType === Node.ELEMENT_NODE) queue(mutation.target);
        } else if (mutation.type === 'childList') {
          mutation.addedNodes.forEach((n) => queue(n.nodeType === Node.TEXT_NODE ? (n.parentElement ?? n) : n));
        }
      }
    });
    observer.observe(document.body, {
      subtree: true,
      childList: true,
      characterData: true,
      attributes: true,
      attributeFilter: [...TRANSLATABLE_ATTRS],
    });

    // Route changes update document.title in <head>; keep it localized too.
    const headObserver = new MutationObserver(() => {
      if (active) applyTitle(lang);
    });
    if (document.head) headObserver.observe(document.head, { subtree: true, childList: true, characterData: true });

    return () => {
      active = false;
      observer.disconnect();
      headObserver.disconnect();
    };
  }, [lang]);

  return null;
}
