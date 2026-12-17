'use client';

import React from 'react';
import ReactMarkdown from 'react-markdown';
import remarkGfm from 'remark-gfm';
import remarkGithubBlockquoteAlert from 'remark-github-blockquote-alert';
import rehypeHighlight from 'rehype-highlight';

/**
 * Single Markdown renderer for every AI response (chat, history, notifications).
 *
 * GFM is enabled (tables, task lists, strikethrough, autolinks), fenced code blocks are syntax
 * highlighted, and raw HTML is never rendered: react-markdown escapes it because no
 * rehype-raw plugin is used. Tables are wrapped so they scroll on mobile.
 */
export function Markdown({ text, className = '' }: { text: string; className?: string }) {
  return (
    <div className={`md ${className}`}>
      <ReactMarkdown
        remarkPlugins={[remarkGfm, remarkGithubBlockquoteAlert]}
        rehypePlugins={[[rehypeHighlight, { detect: false, ignoreMissing: true }]]}
        components={{
          a: ({ node: _node, ...props }) => <a {...props} target="_blank" rel="noopener noreferrer" />,
          table: ({ node: _node, ...props }) => (
            <div className="md-table-wrap">
              <table {...props} />
            </div>
          ),
          input: ({ node: _node, ...props }) => <input {...props} disabled />,
        }}
      >
        {text || ''}
      </ReactMarkdown>
    </div>
  );
}
