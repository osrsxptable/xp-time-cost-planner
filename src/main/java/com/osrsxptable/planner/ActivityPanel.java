package com.osrsxptable.planner;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.GridBagLayout;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.swing.AbstractListModel;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.QuantityFormatter;

public class ActivityPanel extends JPanel
{
	static final String ALL = "All events";
	private static final int ROW_HEIGHT = 38;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

	private final JLabel in = new JLabel();
	private final JLabel out = new JLabel();
	private final JLabel net = new JLabel();
	private final JLabel time = new JLabel();
	private final JComboBox<Object> filter = new JComboBox<>();
	private final JLabel empty = new JLabel();
	private final Events shown = new Events();
	private ActivityLog.View view = new ActivityLog.View(Collections.emptyList(), 0, 0, 0);

	public ActivityPanel(Runnable onClear)
	{
		setLayout(new BorderLayout(0, 6));
		setOpaque(false);

		JPanel totals = new JPanel(new GridBagLayout());
		totals.setBorder(new EmptyBorder(6, 8, 6, 8));
		totals.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		in.setForeground(PlannerPanel.PROFIT);
		out.setForeground(PlannerPanel.COST);
		PlannerPanel.addRow(totals, in);
		PlannerPanel.addRow(totals, out);
		PlannerPanel.addRow(totals, net);
		PlannerPanel.addRow(totals, time);
		JLabel rule = new JLabel();
		rule.setFont(FontManager.getRunescapeSmallFont());
		rule.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		PlannerPanel.setText(rule, "Only coins count. Grey is what items are worth: loot counts once you sell it.",
			PlannerPanel.TEXT_WIDTH);
		PlannerPanel.addRow(totals, rule);

		filter.addItem(ALL);
		for (ActivityEvent.Group group : ActivityEvent.Group.values())
		{
			if (group.listed)
			{
				filter.addItem(group);
			}
		}
		filter.addActionListener(e -> showEvents());
		JButton clear = new JButton("Clear");
		clear.setToolTipText("Delete all events of this account and start the totals again");
		clear.addActionListener(e ->
		{
			if (JOptionPane.showConfirmDialog(this, "Delete all events of this account?", "Clear activity",
				JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
			{
				onClear.run();
			}
		});
		JPanel controls = new JPanel(new BorderLayout(4, 0));
		controls.setOpaque(false);
		controls.add(filter, BorderLayout.CENTER);
		controls.add(clear, BorderLayout.EAST);

		JPanel top = new JPanel(new BorderLayout(0, 6));
		top.setOpaque(false);
		top.add(totals, BorderLayout.NORTH);
		top.add(controls, BorderLayout.CENTER);
		add(top, BorderLayout.NORTH);

		JList<ActivityEvent> list = new JList<>(shown);
		list.setCellRenderer(new Row());
		list.setFixedCellHeight(ROW_HEIGHT);
		list.setFixedCellWidth(PlannerPanel.TEXT_WIDTH);
		list.setFocusable(false);
		list.setOpaque(false);
		add(list, BorderLayout.CENTER);
		empty.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		empty.setBorder(new EmptyBorder(4, 2, 4, 2));
		add(empty, BorderLayout.SOUTH);
		setView(view);
	}

	public void setView(ActivityLog.View view)
	{
		this.view = view;
		in.setText("GP in: " + QuantityFormatter.quantityToStackSize(view.getGpIn()));
		out.setText("GP out: " + QuantityFormatter.quantityToStackSize(view.getGpOut()));
		net.setText("Net: " + QuantityFormatter.quantityToStackSize(view.getNet()));
		net.setForeground(view.getNet() < 0 ? PlannerPanel.COST : view.getNet() > 0 ? PlannerPanel.PROFIT
			: ColorScheme.LIGHT_GRAY_COLOR);
		time.setText("Time this session: " + BossPanel.formatSpan(view.getPlayedMillis()));
		showEvents();
	}

	void setFilter(Object group)
	{
		filter.setSelectedItem(group);
	}

	private void showEvents()
	{
		Object group = filter.getSelectedItem();
		List<ActivityEvent> events = new ArrayList<>(view.getEvents());
		events.removeIf(e -> group != ALL && e.getKind().group != group);
		shown.set(events);
		PlannerPanel.setText(empty, !events.isEmpty() ? "" : view.getEvents().isEmpty()
			? "Nothing yet. Trades, loot, shops, alchemy and deaths show up here as you play."
			: "No events of this kind.", PlannerPanel.TEXT_WIDTH);
		revalidate();
		repaint();
	}

	static String title(ActivityEvent e)
	{
		return e.getKind() == ActivityEvent.Kind.LOOT ? e.getName() : e.getItemName();
	}

	static String detail(ActivityEvent e)
	{
		String count = e.getAmount() > 1 ? " x" + QuantityFormatter.quantityToStackSize(e.getAmount()) : "";
		switch (e.getKind())
		{
			case LOOT:
				return "Loot" + count + ", " + e.getItemName();
			case DEATH:
			case LEFT:
				return e.getKind().label + (e.getAmount() > 1 ? ", +" + (e.getAmount() - 1) + " more" : "");
			default:
				return e.getKind().label + count;
		}
	}

	static String amount(ActivityEvent e)
	{
		if (e.getCoins() != 0)
		{
			return (e.getCoins() > 0 ? "+" : "") + QuantityFormatter.quantityToStackSize(e.getCoins());
		}
		return e.getWorth() > 0 ? QuantityFormatter.quantityToStackSize(e.getWorth()) : "";
	}

	private static String tooltip(ActivityEvent e)
	{
		String gp = "";
		if (e.getCoins() != 0)
		{
			gp = ", " + QuantityFormatter.formatNumber(e.getCoins()) + " gp"
				+ (e.getKind() == ActivityEvent.Kind.GE_SELL ? " after tax" : "");
		}
		else if (e.getWorth() > 0)
		{
			gp = ", worth " + QuantityFormatter.formatNumber(e.getWorth()) + " gp, not counted";
		}
		return title(e) + ", " + detail(e) + gp;
	}

	private static String when(ActivityEvent e)
	{
		ZonedDateTime at = Instant.ofEpochSecond(e.getMinute() * 60).atZone(ZoneId.systemDefault());
		return (at.isAfter(ZonedDateTime.now().minusDays(1)) ? TIME : DAY).format(at);
	}

	private static final class Events extends AbstractListModel<ActivityEvent>
	{
		private List<ActivityEvent> events = Collections.emptyList();

		void set(List<ActivityEvent> events)
		{
			this.events = events;
			fireContentsChanged(this, 0, events.size());
		}

		@Override
		public int getSize()
		{
			return events.size();
		}

		@Override
		public ActivityEvent getElementAt(int index)
		{
			return events.get(index);
		}
	}

	private static final class Row extends JPanel implements ListCellRenderer<ActivityEvent>
	{
		private final JLabel title = new JLabel();
		private final JLabel amount = new JLabel();
		private final JLabel detail = new JLabel();
		private final JLabel when = new JLabel();

		Row()
		{
			setLayout(new BorderLayout());
			setBackground(ColorScheme.DARKER_GRAY_COLOR);
			setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createMatteBorder(0, 0, 2, 0, ColorScheme.DARK_GRAY_COLOR), new EmptyBorder(2, 6, 2, 6)));
			title.setForeground(Color.WHITE);
			detail.setFont(FontManager.getRunescapeSmallFont());
			detail.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			when.setFont(FontManager.getRunescapeSmallFont());
			when.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			add(line(title, amount), BorderLayout.NORTH);
			add(line(detail, when), BorderLayout.SOUTH);
		}

		private static JPanel line(JLabel left, JLabel right)
		{
			JPanel line = new JPanel(new BorderLayout(6, 0));
			line.setOpaque(false);
			line.add(left, BorderLayout.CENTER);
			line.add(right, BorderLayout.EAST);
			return line;
		}

		@Override
		public Component getListCellRendererComponent(JList<? extends ActivityEvent> list, ActivityEvent e, int index,
			boolean selected, boolean focused)
		{
			title.setText(title(e));
			detail.setText(detail(e));
			amount.setText(amount(e));
			amount.setForeground(e.getCoins() > 0 ? PlannerPanel.PROFIT : e.getCoins() < 0 ? PlannerPanel.COST
				: ColorScheme.LIGHT_GRAY_COLOR);
			when.setText(when(e));
			setToolTipText(tooltip(e));
			return this;
		}
	}
}
