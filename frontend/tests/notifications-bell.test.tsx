import React from 'react';
import { describe, expect, it } from 'vitest';
import { render } from '@testing-library/react';
import { NotificationTypeIcon, notificationTypeLabel } from '@/components/notifications-bell';

describe('notification visuals', () => {
  it('maps known types to labels and falls back for unknown ones', () => {
    expect(notificationTypeLabel('TASK')).toBe('Task');
    expect(notificationTypeLabel('health')).toBe('Health');
    expect(notificationTypeLabel('SOMETHING_NEW')).toBe('Reminder');
    expect(notificationTypeLabel(undefined)).toBe('Reminder');
  });

  it('renders a decorative icon hidden from assistive technology', () => {
    const { container } = render(<NotificationTypeIcon type="FINANCE" />);
    const wrapper = container.firstElementChild as HTMLElement;
    expect(wrapper).toHaveAttribute('aria-hidden', 'true');
    expect(wrapper.querySelector('svg')).not.toBeNull();
  });
});
