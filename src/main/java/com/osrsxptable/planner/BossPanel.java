package com.osrsxptable.planner;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridBagLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.QuantityFormatter;

public class BossPanel extends JPanel
{
	private static final Color HIGHLIGHT = new Color(0xFF, 0xB8, 0x3F);

	private final BiConsumer<String, Integer> onGoal;
	private final JLabel sessionTime = new JLabel();
	private final JLabel kills = new JLabel();
	private final MoneyLines money = new MoneyLines(": ");
	private final JLabel empty = new JLabel();
	private final JPanel list = new JPanel();
	private final Map<String, Row> rows = new HashMap<>();

	public BossPanel(BiConsumer<String, Integer> onGoal)
	{
		this.onGoal = onGoal;
		setLayout(new BorderLayout(0, 6));
		setOpaque(false);

		JPanel top = new JPanel(new GridBagLayout());
		top.setBorder(new EmptyBorder(6, 8, 6, 8));
		top.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		PlannerPanel.addRow(top, sessionTime);
		PlannerPanel.addRow(top, kills);
		money.addTo(top);
		add(top, BorderLayout.NORTH);

		list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
		list.setOpaque(false);
		empty.setText("No boss kills yet this session.");
		empty.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		empty.setBorder(new EmptyBorder(4, 2, 4, 2));
		add(list, BorderLayout.CENTER);
		setSnapshot(null);
	}

	public void setSnapshot(BossSession.Snapshot s)
	{
		list.removeAll();
		if (s == null || s.getBosses().isEmpty())
		{
			sessionTime.setText("Time at bosses: -");
			kills.setText("Kills: 0");
			money.show(null, null, Collections.emptyList(), "Loot: -");
			list.add(empty);
			revalidate();
			repaint();
			return;
		}
		sessionTime.setText("Time at bosses: " + formatSpan(s.getActiveMillis()));
		kills.setText("Kills: " + QuantityFormatter.formatNumber(s.getKills()));
		money.show(s.getMoney(), s.getNetMoney(), s.getNotInNet(), "Loot: 0 gp");
		for (BossSession.BossStats b : s.getBosses())
		{
			Row row = rows.computeIfAbsent(b.getName(), Row::new);
			row.update(b);
			list.add(row);
		}
		revalidate();
		repaint();
	}

	static String formatTime(double seconds)
	{
		if (Double.isNaN(seconds))
		{
			return "-";
		}
		long whole = (long) Math.floor(seconds);
		long tenths = Math.round((seconds - whole) * 10);
		if (tenths == 10)
		{
			whole++;
			tenths = 0;
		}
		String base = whole >= 3600
			? String.format(Locale.ROOT, "%d:%02d:%02d", whole / 3600, whole / 60 % 60, whole % 60)
			: String.format(Locale.ROOT, "%d:%02d", whole / 60, whole % 60);
		return tenths == 0 ? base : base + "." + tenths;
	}

	static String formatSpan(long millis)
	{
		long minutes = Math.round(millis / 60_000.0);
		if (minutes < 60)
		{
			return minutes + " m";
		}
		return minutes / 60 + " h " + minutes % 60 + " m";
	}

	static String formatGp(long gp)
	{
		return QuantityFormatter.quantityToStackSize(gp) + " gp";
	}

	private static String perHourSuffix(double perHour)
	{
		if (Double.isNaN(perHour))
		{
			return "";
		}
		return " (" + QuantityFormatter.quantityToStackSize(Math.round(perHour)) + "/h)";
	}

	private static String formatRate(double perHour)
	{
		if (Double.isNaN(perHour))
		{
			return "-/h";
		}
		return (perHour < 10 ? String.format(Locale.ROOT, "%.1f", perHour) : String.valueOf(Math.round(perHour))) + "/h";
	}

	private static final class MoneyLines
	{
		private final String separator;
		private final JLabel loot = new JLabel();
		private final JLabel supplies = new JLabel();
		private final JLabel net = new JLabel();
		private final JLabel notInNet = new JLabel();
		private final JLabel unpriced = new JLabel();

		MoneyLines(String separator)
		{
			this.separator = separator;
			supplies.setForeground(PlannerPanel.COST);
			unpriced.setForeground(PlannerPanel.WARNING);
			notInNet.setForeground(PlannerPanel.WARNING);
		}

		void addTo(JPanel panel)
		{
			PlannerPanel.addRow(panel, loot);
			PlannerPanel.addRow(panel, supplies);
			PlannerPanel.addRow(panel, net);
			PlannerPanel.addRow(panel, notInNet);
			PlannerPanel.addRow(panel, unpriced);
		}

		void setSmall()
		{
			loot.setFont(FontManager.getRunescapeSmallFont());
			supplies.setFont(FontManager.getRunescapeSmallFont());
			net.setFont(FontManager.getRunescapeSmallFont());
			unpriced.setFont(FontManager.getRunescapeSmallFont());
		}

		void show(BossSession.Money m, BossSession.Money lootSeen, List<String> noLootSeen, String noLoot)
		{
			boolean looted = m != null && m.getLoot() > 0;
			boolean used = m != null && m.getSupplies() > 0;
			boolean netKnown = used && lootSeen.getLoot() > 0;
			loot.setText(looted ? line("Loot", m.getLoot(), m.getLootPerHour()) : noLoot);
			loot.setForeground(looted ? PlannerPanel.PROFIT : ColorScheme.LIGHT_GRAY_COLOR);
			supplies.setVisible(used);
			net.setVisible(netKnown);
			if (used)
			{
				supplies.setText(line("Supplies", m.getSupplies(), m.getSuppliesPerHour()));
			}
			if (netKnown)
			{
				net.setText(line("Net", lootSeen.getNet(),
					noLootSeen.isEmpty() ? lootSeen.getNetPerHour() : Double.NaN));
				net.setForeground(lootSeen.getNet() < 0 ? PlannerPanel.COST : PlannerPanel.PROFIT);
			}
			PlannerPanel.setText(notInNet, !netKnown || noLootSeen.isEmpty() ? ""
				: "Not in net, no loot seen: " + String.join(", ", noLootSeen), PlannerPanel.TEXT_WIDTH);
			PlannerPanel.setText(unpriced, m == null || m.getUnpriced().isEmpty() ? ""
				: "Not counted, no price: " + String.join(", ", m.getUnpriced()), PlannerPanel.TEXT_WIDTH);
		}

		private String line(String name, long gp, double perHour)
		{
			return name + separator + formatGp(gp) + perHourSuffix(perHour);
		}
	}

	private final class Row extends JPanel
	{
		private final String boss;
		private final JLabel name = new JLabel();
		private final JLabel count = new JLabel();
		private final JLabel times = new JLabel();
		private final MoneyLines money = new MoneyLines(" ");
		private final JLabel kcLabel = new JLabel();
		private final JTextField goalField = new JTextField(5);
		private final JLabel goalHours = new JLabel();
		private Integer goal;

		Row(String boss)
		{
			this.boss = boss;
			setLayout(new BorderLayout());
			setBorder(new EmptyBorder(0, 0, 4, 0));
			setOpaque(false);

			JPanel header = new JPanel(new BorderLayout(6, 0));
			header.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			header.setBorder(new EmptyBorder(4, 6, 4, 6));
			name.setText(boss);
			name.setToolTipText(boss);
			name.setForeground(Color.WHITE);
			count.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			header.add(name, BorderLayout.CENTER);
			header.add(count, BorderLayout.EAST);
			add(header, BorderLayout.NORTH);

			JPanel details = new JPanel(new GridBagLayout());
			details.setBackground(ColorScheme.DARK_GRAY_COLOR);
			details.setBorder(new EmptyBorder(4, 6, 6, 6));
			times.setFont(FontManager.getRunescapeSmallFont());
			money.setSmall();
			PlannerPanel.addRow(details, times);
			money.addTo(details);

			JPanel goalRow = new JPanel(new BorderLayout(4, 0));
			goalRow.setOpaque(false);
			kcLabel.setFont(FontManager.getRunescapeSmallFont());
			goalHours.setFont(FontManager.getRunescapeSmallFont());
			goalField.setToolTipText("Kill count goal");
			goalField.addActionListener(e -> applyGoal());
			goalField.addFocusListener(new FocusAdapter()
			{
				@Override
				public void focusLost(FocusEvent e)
				{
					applyGoal();
				}
			});
			goalRow.add(kcLabel, BorderLayout.WEST);
			goalRow.add(goalField, BorderLayout.CENTER);
			goalRow.add(goalHours, BorderLayout.EAST);
			PlannerPanel.addRow(details, goalRow);
			add(details, BorderLayout.CENTER);
		}

		private void applyGoal()
		{
			String text = goalField.getText();
			Integer parsed = BossSession.parseGoal(text);
			if (parsed == null && !text.trim().isEmpty())
			{
				goalField.setText(goal == null ? "" : String.valueOf(goal));
				return;
			}
			if (parsed == null ? goal != null : !parsed.equals(goal))
			{
				goal = parsed;
				onGoal.accept(boss, parsed);
			}
		}

		void update(BossSession.BossStats b)
		{
			count.setText(b.getKills() == 1 ? "1 kill" : QuantityFormatter.formatNumber(b.getKills()) + " kills");
			String best = b.getBestSeconds() == null ? "-" : formatTime(b.getBestSeconds());
			times.setText("<html>Avg " + formatTime(Double.isNaN(b.getAverageSeconds()) ? Double.NaN : Math.round(b.getAverageSeconds())) + " · best <font color='#ffb83f'>"
				+ best + "</font> · " + formatRate(b.getKillsPerHour()) + "</html>");
			times.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			money.show(b.getMoney(), b.getMoney(), Collections.emptyList(), "Loot: none counted yet");
			kcLabel.setText("KC " + QuantityFormatter.formatNumber(b.getKc()) + "  goal");
			kcLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			if (!goalField.hasFocus())
			{
				goal = b.getGoal();
				goalField.setText(goal == null ? "" : String.valueOf(goal));
			}
			if (b.getGoal() == null)
			{
				goalHours.setText(" ");
			}
			else if (b.getGoal() <= b.getKc())
			{
				goalHours.setText("done");
			}
			else
			{
				goalHours.setText("→ " + PlannerPanel.formatHours(b.getHoursToGoal()));
			}
			goalHours.setForeground(HIGHLIGHT);
		}
	}
}
