package com.osrsxptable.planner;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.IntToLongFunction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.materialtabs.MaterialTab;
import net.runelite.client.ui.components.materialtabs.MaterialTabGroup;
import net.runelite.client.util.QuantityFormatter;

/**
 * Side panel: a summary on top and one collapsible row per skill.
 * All methods run on the Swing thread.
 */
public class PlannerPanel extends PluginPanel
{
	private static final Color PROFIT = new Color(0x4C, 0xC1, 0x52);
	private static final Color COST = new Color(0xE0, 0x6C, 0x5A);

	private final Map<Skill, List<TrainingMethod>> allMethods;
	private final SkillIconManager icons;
	private final Map<Skill, SkillRow> rows = new EnumMap<>(Skill.class);
	private final JLabel totalHours = new JLabel();
	private final JLabel totalGp = new JLabel();
	private final JLabel skillsLeft = new JLabel();
	private final JLabel status = new JLabel();
	private final BossPanel bossPanel;

	private int[] xp;
	private Map<Skill, Double> rates = Collections.emptyMap();
	private IntToLongFunction price = id -> 0;
	private boolean defaultMax;
	private boolean showMembers = true;

	public PlannerPanel(Map<Skill, List<TrainingMethod>> allMethods, SkillIconManager icons)
	{
		this(allMethods, icons, (boss, goal) ->
		{
		});
	}

	public PlannerPanel(Map<Skill, List<TrainingMethod>> allMethods, SkillIconManager icons,
		BiConsumer<String, Integer> onBossGoal)
	{
		this.allMethods = allMethods;
		this.icons = icons;
		setBorder(new EmptyBorder(8, 8, 8, 8));
		setLayout(new BorderLayout(0, 6));

		JPanel header = new JPanel(new BorderLayout(0, 4));
		header.setOpaque(false);
		JLabel title = new JLabel("XP Time & Cost Planner");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);
		header.add(title, BorderLayout.NORTH);
		JPanel display = new JPanel(new BorderLayout());
		display.setOpaque(false);
		MaterialTabGroup tabs = new MaterialTabGroup(display);
		tabs.setLayout(new GridLayout(1, 0, 4, 0));
		header.add(tabs, BorderLayout.CENTER);
		add(header, BorderLayout.NORTH);
		add(display, BorderLayout.CENTER);

		JPanel skillsView = new JPanel(new BorderLayout(0, 6));
		skillsView.setOpaque(false);
		JPanel top = new JPanel(new GridLayout(0, 1, 0, 2));
		top.setBorder(new EmptyBorder(6, 8, 6, 8));
		top.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		top.add(skillsLeft);
		top.add(totalHours);
		top.add(totalGp);
		top.add(status);
		skillsView.add(top, BorderLayout.NORTH);

		JPanel list = new JPanel();
		list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
		for (Skill skill : trainableSkills())
		{
			SkillRow row = new SkillRow(skill);
			rows.put(skill, row);
			list.add(row);
		}
		skillsView.add(list, BorderLayout.CENTER);

		bossPanel = new BossPanel(onBossGoal);
		MaterialTab skillsTab = new MaterialTab("Skills", tabs, skillsView);
		MaterialTab bossesTab = new MaterialTab("Bosses", tabs, bossPanel);
		tabs.addTab(skillsTab);
		tabs.addTab(bossesTab);
		tabs.select(skillsTab);
		refresh();
	}

	public void setBosses(BossSession.Snapshot snapshot)
	{
		bossPanel.setSnapshot(snapshot);
	}

	public void setRates(Map<Skill, Double> rates)
	{
		this.rates = rates == null ? Collections.emptyMap() : rates;
		refresh();
	}

	/** All skills except the deprecated overall entry. */
	static List<Skill> trainableSkills()
	{
		List<Skill> list = new ArrayList<>();
		for (Skill skill : Skill.values())
		{
			if (!"OVERALL".equals(skill.name()))
			{
				list.add(skill);
			}
		}
		return list;
	}

	public void setOptions(boolean defaultMax, boolean showMembers)
	{
		this.defaultMax = defaultMax;
		this.showMembers = showMembers;
		rows.values().forEach(SkillRow::reloadMethods);
		refresh();
	}

	/** New skill XP (indexed by Skill ordinal) and a price lookup; xp may be null when logged out. */
	public void setData(int[] xp, IntToLongFunction price)
	{
		boolean first = this.xp == null && xp != null;
		this.xp = xp;
		this.price = price;
		if (first)
		{
			rows.values().forEach(SkillRow::pickDefaultMethod);
		}
		refresh();
	}

	public void expand(Skill skill, boolean expanded)
	{
		rows.get(skill).setExpanded(expanded);
	}

	public void refresh()
	{
		List<PlanCalculator.SkillPlan> plans = new ArrayList<>();
		for (SkillRow row : rows.values())
		{
			PlanCalculator.SkillPlan p = row.update();
			if (p != null)
			{
				plans.add(p);
			}
		}
		if (xp == null)
		{
			status.setText("Log in to load your stats");
			skillsLeft.setText(" ");
			totalHours.setText(" ");
			totalGp.setText(" ");
			return;
		}
		PlanCalculator.Summary s = PlanCalculator.summarize(plans);
		status.setText(s.isMissingRate() ? "Some skills have no method shown" : " ");
		skillsLeft.setText("Skills below target: " + s.getSkillsLeft());
		totalHours.setText("Total time: " + formatHours(s.getHours()));
		setGpLabel(totalGp, "Net ", s.getGp(), true);
		revalidate();
		repaint();
	}

	static String formatHours(double h)
	{
		if (Double.isNaN(h))
		{
			return "-";
		}
		if (h < 10)
		{
			return String.format(Locale.ROOT, "%.1f h", h);
		}
		return QuantityFormatter.formatNumber(Math.round(h)) + " h";
	}

	static String formatGp(long gp)
	{
		return QuantityFormatter.quantityToStackSize(Math.abs(gp)) + " gp";
	}

	static String formatRate(double xpPerHour)
	{
		if (xpPerHour >= 10_000)
		{
			return Math.round(xpPerHour / 1000) + "k";
		}
		if (xpPerHour >= 1000)
		{
			return String.format(Locale.ROOT, "%.1fk", xpPerHour / 1000);
		}
		return String.valueOf(Math.round(xpPerHour));
	}

	private static void setGpLabel(JLabel label, String prefix, Long gp, boolean hasItems)
	{
		if (!hasItems || gp == null)
		{
			label.setText(prefix + "GP: untradeable/none");
			label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		}
		else if (gp >= 0)
		{
			label.setText(prefix + "GP profit: " + formatGp(gp));
			label.setForeground(PROFIT);
		}
		else
		{
			label.setText(prefix + "GP cost: " + formatGp(gp));
			label.setForeground(COST);
		}
	}

	/** Parses "99", "200m", "200M" or "max"; returns 0 when invalid, -1 for 200M XP. */
	static int parseTarget(String text)
	{
		String t = text.trim().toLowerCase(Locale.ROOT);
		if (t.equals("200m") || t.equals("max") || t.equals("200000000"))
		{
			return -1;
		}
		try
		{
			int level = Integer.parseInt(t);
			return level >= 2 && level <= Experience.MAX_VIRT_LEVEL ? level : 0;
		}
		catch (NumberFormatException e)
		{
			return 0;
		}
	}

	private final class SkillRow extends JPanel
	{
		private final Skill skill;
		private final JLabel name = new JLabel();
		private final JLabel right = new JLabel();
		private final JPanel details = new JPanel(new GridLayout(0, 1, 0, 2));
		private final JComboBox<TrainingMethod> methodBox = new JComboBox<>();
		private final JTextField targetField = new JTextField();
		private final JLabel xpLeftLabel = new JLabel();
		private final JLabel rateLabel = new JLabel();
		private final JLabel ownRateLabel = new JLabel();
		private final JCheckBox useOwnRate = new JCheckBox("Plan with my rate");
		private final JLabel hoursLabel = new JLabel();
		private final JLabel actionsLabel = new JLabel();
		private final JLabel gpLabel = new JLabel();
		private final JLabel noteLabel = new JLabel();
		/** Target typed by the user: 0 = default, -1 = 200M, else a level. */
		private int customTarget;
		private boolean updating;

		SkillRow(Skill skill)
		{
			this.skill = skill;
			setLayout(new BorderLayout());
			setBorder(new EmptyBorder(0, 0, 4, 0));

			JPanel header = new JPanel(new BorderLayout(6, 0));
			header.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			header.setBorder(new EmptyBorder(4, 6, 4, 6));
			header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			if (icons != null)
			{
				name.setIcon(new ImageIcon(icons.getSkillImage(skill, true)));
			}
			name.setForeground(Color.WHITE);
			right.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			header.add(name, BorderLayout.WEST);
			header.add(right, BorderLayout.EAST);
			header.addMouseListener(new MouseAdapter()
			{
				@Override
				public void mouseClicked(MouseEvent e)
				{
					setExpanded(!details.isVisible());
				}
			});
			add(header, BorderLayout.NORTH);

			details.setBackground(ColorScheme.DARK_GRAY_COLOR);
			details.setBorder(BorderFactory.createEmptyBorder(4, 6, 6, 6));
			JPanel targetRow = new JPanel(new BorderLayout(6, 0));
			targetRow.setOpaque(false);
			targetRow.add(new JLabel("Target (level or 200M):"), BorderLayout.WEST);
			targetRow.add(targetField, BorderLayout.CENTER);
			targetField.setToolTipText("Leave empty to use the default target");
			targetField.addActionListener(e -> applyTarget());
			targetField.addFocusListener(new java.awt.event.FocusAdapter()
			{
				@Override
				public void focusLost(java.awt.event.FocusEvent e)
				{
					applyTarget();
				}
			});
			methodBox.addActionListener(e ->
			{
				if (!updating)
				{
					refresh();
				}
			});
			details.add(targetRow);
			details.add(methodBox);
			details.add(xpLeftLabel);
			details.add(rateLabel);
			details.add(ownRateLabel);
			useOwnRate.setOpaque(false);
			useOwnRate.setToolTipText("Work out the hours with your XP rate from this session");
			useOwnRate.addActionListener(e -> refresh());
			details.add(useOwnRate);
			details.add(hoursLabel);
			details.add(actionsLabel);
			details.add(gpLabel);
			details.add(noteLabel);
			details.setVisible(false);
			add(details, BorderLayout.CENTER);
			reloadMethods();
		}

		void setExpanded(boolean expanded)
		{
			details.setVisible(expanded);
			revalidate();
		}

		private void applyTarget()
		{
			String text = targetField.getText();
			int parsed = text.trim().isEmpty() ? 0 : parseTarget(text);
			if (parsed == 0 && !text.trim().isEmpty())
			{
				targetField.setText(customTarget == 0 ? "" : customTarget < 0 ? "200M" : String.valueOf(customTarget));
				return;
			}
			customTarget = parsed;
			refresh();
		}

		private List<TrainingMethod> visibleMethods()
		{
			List<TrainingMethod> list = new ArrayList<>();
			for (TrainingMethod m : allMethods.getOrDefault(skill, Collections.emptyList()))
			{
				if (showMembers || !m.isMembers())
				{
					list.add(m);
				}
			}
			return list;
		}

		void reloadMethods()
		{
			Object selected = methodBox.getSelectedItem();
			updating = true;
			methodBox.removeAllItems();
			visibleMethods().forEach(methodBox::addItem);
			if (selected != null)
			{
				methodBox.setSelectedItem(selected);
			}
			updating = false;
		}

		/** Picks the highest-level method the player can already use. */
		void pickDefaultMethod()
		{
			if (xp == null || methodBox.getItemCount() == 0)
			{
				return;
			}
			int level = Experience.getLevelForXp(xp[skill.ordinal()]);
			int pick = 0;
			for (int i = 0; i < methodBox.getItemCount(); i++)
			{
				if (methodBox.getItemAt(i).getLevel() <= level)
				{
					pick = i;
				}
			}
			updating = true;
			methodBox.setSelectedIndex(pick);
			updating = false;
		}

		PlanCalculator.SkillPlan update()
		{
			if (xp == null)
			{
				name.setText(skill.getName());
				right.setText("");
				setDetails(null, null, 0, null);
				return null;
			}
			int current = xp[skill.ordinal()];
			boolean max = customTarget < 0 || (customTarget == 0 && defaultMax);
			int targetLevel = customTarget > 0 ? customTarget : 99;
			int target = PlanCalculator.targetXp(targetLevel, max);
			TrainingMethod method = (TrainingMethod) methodBox.getSelectedItem();
			Double own = rates.get(skill);
			if (own == null && useOwnRate.isSelected())
			{
				useOwnRate.setSelected(false);
			}
			useOwnRate.setEnabled(own != null);
			boolean usingOwn = own != null && useOwnRate.isSelected();
			PlanCalculator.SkillPlan plan = PlanCalculator.plan(current, target, method, price,
				usingOwn ? own : Double.NaN);

			name.setText(skill.getName() + "  " + Experience.getLevelForXp(current));
			String targetText = max ? "200M" : String.valueOf(targetLevel);
			right.setText(plan.getXpLeft() == 0 ? "Done (" + targetText + ")"
				: "→ " + targetText + "  " + formatHours(plan.getHours()));
			setDetails(plan, method, current, usingOwn ? own : null);
			return plan;
		}

		private void setDetails(PlanCalculator.SkillPlan plan, TrainingMethod method, int current, Double usedOwnRate)
		{
			if (plan == null)
			{
				xpLeftLabel.setText("XP left: -");
				rateLabel.setText(" ");
				ownRateLabel.setText(" ");
				hoursLabel.setText(" ");
				actionsLabel.setText(" ");
				gpLabel.setText(" ");
				noteLabel.setText(" ");
				return;
			}
			xpLeftLabel.setText("XP: " + QuantityFormatter.formatNumber(current) + "  left: "
				+ QuantityFormatter.formatNumber(plan.getXpLeft()));
			Double own = rates.get(skill);
			ownRateLabel.setText("Your rate this session: " + (own == null ? "-" : formatRate(own) + " XP/h"));
			ownRateLabel.setForeground(own == null ? ColorScheme.LIGHT_GRAY_COLOR : PROFIT);
			if (method == null)
			{
				rateLabel.setText(usedOwnRate == null ? "No method listed"
					: "XP/h (yours): " + QuantityFormatter.formatNumber(Math.round(usedOwnRate)));
				hoursLabel.setText(usedOwnRate == null ? " " : "Hours left: " + formatHours(plan.getHours()));
				actionsLabel.setText(" ");
				gpLabel.setText(" ");
				noteLabel.setText(" ");
				return;
			}
			rateLabel.setText(usedOwnRate == null
				? "XP/h: " + QuantityFormatter.formatNumber(Math.round(method.getXpPerHour()))
				: "XP/h (yours): " + QuantityFormatter.formatNumber(Math.round(usedOwnRate)));
			hoursLabel.setText("Hours left: " + formatHours(plan.getHours()));
			actionsLabel.setText("Actions left: " + (plan.getActions() < 0 ? "-"
				: QuantityFormatter.formatNumber(plan.getActions())));
			setGpLabel(gpLabel, "", plan.getGp(), method.hasItems());
			int level = Experience.getLevelForXp(current);
			noteLabel.setText(level < method.getLevel() ? "Needs level " + method.getLevel()
				: method.isMembers() ? "Members" : "Free-to-play");
		}
	}
}
