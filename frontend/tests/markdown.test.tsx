import React from 'react';
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { Markdown } from '@/components/markdown';

describe('Markdown renderer', () => {
  it('renders a heading hierarchy', () => {
    render(<Markdown text={'# Main\n\n## Section\n\n### Subsection\n\n#### Detail'} />);
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Main');
    expect(screen.getByRole('heading', { level: 2 })).toHaveTextContent('Section');
    expect(screen.getByRole('heading', { level: 3 })).toHaveTextContent('Subsection');
    expect(screen.getByRole('heading', { level: 4 })).toHaveTextContent('Detail');
  });

  it('renders nested bullet, numbered and task lists', () => {
    const { container } = render(
      <Markdown text={'1. First\n   - nested bullet\n     1. nested number\n\n- [x] done\n- [ ] open'} />,
    );
    expect(container.querySelector('ol li ul li')).toBeTruthy();
    expect(container.querySelector('ol li ul li ol li')).toBeTruthy();
    const checkboxes = container.querySelectorAll('input[type="checkbox"]');
    expect(checkboxes.length).toBe(2);
    expect((checkboxes[0] as HTMLInputElement).checked).toBe(true);
    expect((checkboxes[1] as HTMLInputElement).checked).toBe(false);
  });

  it('renders comparison tables in a horizontal scroll wrapper', () => {
    const { container } = render(<Markdown text={'| Goal | Progress |\n|---|---|\n| Weight | 81% |'} />);
    const wrapper = container.querySelector('.md-table-wrap');
    expect(wrapper).toBeTruthy();
    expect(wrapper?.querySelector('table')).toBeTruthy();
    expect(screen.getByRole('columnheader', { name: 'Goal' })).toBeInTheDocument();
    expect(screen.getByRole('cell', { name: '81%' })).toBeInTheDocument();
  });

  it('renders fenced code with syntax highlighting and inline code', () => {
    const { container } = render(<Markdown text={'Use `npm test`.\n\n```ts\nconst answer = 42;\n```'} />);
    const code = container.querySelector('pre code');
    expect(code).toBeTruthy();
    expect(code?.className).toContain('hljs');
    expect(code?.querySelector('.hljs-keyword')).toBeTruthy();
    expect(container.querySelector('p code')).toHaveTextContent('npm test');
  });

  it('renders blockquotes and GitHub-style callouts', () => {
    const { container } = render(<Markdown text={'> [!WARNING]\n> Free quota may be exhausted.\n\n> plain quote'} />);
    const alert = container.querySelector('.markdown-alert-warning');
    expect(alert).toBeTruthy();
    expect(alert).toHaveTextContent('Free quota may be exhausted.');
    expect(container.querySelector('blockquote')).toHaveTextContent('plain quote');
  });

  it('never renders raw HTML (XSS protection)', () => {
    const { container } = render(
      <Markdown text={'<script>alert(1)</script>\n\n<img src="x" onerror="alert(1)" />\n\n<a href="javascript:alert(1)">click</a>'} />,
    );
    expect(container.querySelector('script')).toBeNull();
    expect(container.querySelector('img')).toBeNull();
    expect(container.querySelector('a[href^="javascript:"]')).toBeNull();
  });

  it('opens links safely in a new tab', () => {
    render(<Markdown text={'[LIFORA](https://lifora.oxytumzone.com)'} />);
    const link = screen.getByRole('link', { name: 'LIFORA' });
    expect(link).toHaveAttribute('href', 'https://lifora.oxytumzone.com');
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('renders partially streamed markdown without crashing', () => {
    const { container } = render(<Markdown text={'## Partial answer\n\n```ts\nconst value ='} />);
    expect(container.querySelector('h2')).toHaveTextContent('Partial answer');
    expect(container.querySelector('pre code')).toBeTruthy();
  });

  it('renders chat history content the same way after reload', () => {
    const history = '**Bold fact**\n\n| A | B |\n|---|---|\n| 1 | 2 |';
    const first = render(<Markdown text={history} />);
    const firstHtml = first.container.innerHTML;
    first.unmount();
    const second = render(<Markdown text={history} />);
    expect(second.container.innerHTML).toBe(firstHtml);
  });
});
