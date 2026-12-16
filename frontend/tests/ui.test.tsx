import React from 'react';
import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Empty, Progress, StatusBadge, Switch, Tabs, humanize } from '@/components/ui';

describe('ui primitives', () => {
  it('humanizes enum-like values', () => {
    expect(humanize('IN_PROGRESS')).toBe('In Progress');
    expect(humanize(null)).toBe('');
  });

  it('renders a status badge with the humanized label', () => {
    render(<StatusBadge value="DONE" />);
    expect(screen.getByText('Done')).toBeInTheDocument();
  });

  it('clamps progress to 0-100 and exposes it accessibly', () => {
    render(<Progress value={140} />);
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '100');
  });

  it('renders an empty state and fires its action', async () => {
    let clicked = false;
    render(
      <Empty
        title="Nothing here yet"
        message="Add your first record"
        action={<button onClick={() => { clicked = true; }}>Add record</button>}
      />,
    );
    expect(screen.getByText('Nothing here yet')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Add record' }));
    expect(clicked).toBe(true);
  });

  it('toggles a switch through its accessible role', async () => {
    function Host() {
      const [on, setOn] = React.useState(false);
      return <Switch checked={on} onChange={setOn} label="Enable reminders" />;
    }
    render(<Host />);
    const toggle = screen.getByRole('switch', { name: /enable reminders/i });
    expect(toggle).toHaveAttribute('aria-checked', 'false');
    await userEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-checked', 'true');
  });

  it('switches tabs through the tablist', async () => {
    function Host() {
      const [value, setValue] = React.useState('one');
      return (
        <Tabs
          value={value}
          onChange={setValue}
          tabs={[
            { value: 'one', label: 'First' },
            { value: 'two', label: 'Second' },
          ]}
        />
      );
    }
    render(<Host />);
    await userEvent.click(screen.getByRole('tab', { name: 'Second' }));
    expect(screen.getByRole('tab', { name: 'Second' })).toHaveAttribute('aria-selected', 'true');
  });
});
