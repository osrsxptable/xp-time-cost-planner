package com.osrsxptable.planner;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.FontMetrics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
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
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.ImageIcon;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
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

public class PlannerPanel extends PluginPanel
{
	static final Color PROFIT = new Color(0x4C, 0xC1, 0x52);
	static final Color COST = new Color(0xE0, 0x6C, 0x5A);
	static final Color WARNING = new Color(0xE5, 0xB0, 0x4C);
	static final int TEXT_WIDTH = PANEL_WIDTH - 32;
	private static final int STEP_TEXT_WIDTH = TEXT_WIDTH - 12;

	private final Map<Skill, List<TrainingMethod>> allMethods;
	private final SkillIconManager icons;
	private final BiConsumer<Skill, SavedPlans.Plan> onPlan;
	private final Map<Skill, SkillRow> rows = new EnumMap<>(Skill.class);
	private final JLabel totalHours = new JLabel();
	private final JLabel totalGp = new JLabel();
	private final JLabel skillsLeft = new JLabel();
	private final JLabel status = new JLabel();
	private final BossPanel bossPanel;
	private final ActivityPanel activityPanel;

	private int[] xp;
	private Map<Skill, Double> rates = Collections.emptyMap();
	private IntToLongFunction price = id -> 0;
	private int slayerLeft;
	private double slayerHours = Double.NaN;
	private boolean defaultMax;
	private boolean showMembers = true;

	public PlannerPanel(Map<Skill, List<TrainingMethod>> allMethods, SkillIconManager icons)
	{
		this(allMethods, icons, (boss, goal) ->
		{
		}, (skill, plan) ->
		{
		}, () ->
		{
		});
	}

	public PlannerPanel(Map<Skill, List<TrainingMethod>> allMethods, SkillIconManager icons,
		BiConsumer<String, Integer> onBossGoal, BiConsumer<Skill, SavedPlans.Plan> onPlan,
		Runnable onClearActivity)
	{
		this.allMethods = allMethods;
		this.onPlan = onPlan;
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
		JPanel top = new JPanel(new GridBagLayout());
		top.setBorder(new EmptyBorder(6, 8, 6, 8));
		top.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		addRow(top, skillsLeft);
		addRow(top, totalHours);
		addRow(top, totalGp);
		addRow(top, status);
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
		activityPanel = new ActivityPanel(onClearActivity);
		MaterialTab skillsTab = new MaterialTab("Skills", tabs, skillsView);
		MaterialTab bossesTab = new MaterialTab("Bosses", tabs, bossPanel);
		tabs.addTab(skillsTab);
		tabs.addTab(bossesTab);
		tabs.addTab(new MaterialTab("Activity", tabs, activityPanel));
		tabs.select(skillsTab);
		refresh();
	}

	public void setBosses(BossSession.Snapshot snapshot)
	{
		bossPanel.setSnapshot(snapshot);
	}

	public void setActivity(ActivityLog.View view)
	{
		activityPanel.setView(view);
	}

	public void setSlayerTask(int left, double hours)
	{
		slayerLeft = left;
		slayerHours = hours;
		refresh();
	}

	public void setRates(Map<Skill, Double> rates)
	{
		this.rates = rates == null ? Collections.emptyMap() : rates;
		refresh();
	}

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

	public void setPlans(Map<Skill, SavedPlans.Plan> plans)
	{
		rows.forEach((skill, row) -> row.setPlan(plans.getOrDefault(skill, SavedPlans.Plan.NONE)));
		refresh();
	}

	public void setData(int[] xp, IntToLongFunction price)
	{
		this.xp = xp;
		this.price = price;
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
			setText(status, "Log in to load your stats", TEXT_WIDTH);
			setText(skillsLeft, "", TEXT_WIDTH);
			setText(totalHours, "", TEXT_WIDTH);
			setText(totalGp, "", TEXT_WIDTH);
			return;
		}
		PlanCalculator.Summary s = PlanCalculator.summarize(plans);
		List<String> notes = new ArrayList<>();
		if (s.getSkillsNotCounted() > 0)
		{
			notes.add("* Some levels have no usable method and are not counted (" + skills(s.getSkillsNotCounted()) + ").");
		}
		if (s.getSkillsGpMissing() > 0)
		{
			notes.add("GP is not counted where a price or cost is missing (" + skills(s.getSkillsGpMissing()) + ").");
		}
		setText(status, String.join("\n", notes), TEXT_WIDTH);
		setText(skillsLeft, "Skills below target: " + s.getSkillsLeft(), TEXT_WIDTH);
		setText(totalHours, "Total time: " + formatHours(s.getHours()) + (s.getSkillsNotCounted() > 0 ? "*" : ""),
			TEXT_WIDTH);
		setGpLabel(totalGp, "Net ", s.getGp(), s.getSkillsGpMissing() > 0 ? "not known" : null);
		totalGp.setVisible(true);
		revalidate();
		repaint();
	}

	private static String skills(int count)
	{
		return count + (count == 1 ? "~skill" : "~skills");
	}

	static void addRow(JPanel panel, Component row)
	{
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(1, 0, 1, 0);
		panel.add(row, c);
	}

	static void setText(JLabel label, String text, int width)
	{
		label.setVisible(!text.isEmpty());
		FontMetrics metrics = label.getFontMetrics(label.getFont());
		List<String> lines = new ArrayList<>();
		for (String paragraph : text.split("\n"))
		{
			String line = "";
			for (String word : paragraph.split(" "))
			{
				String longer = line.isEmpty() ? word : line + " " + word;
				if (!line.isEmpty() && metrics.stringWidth(longer) > width)
				{
					lines.add(line.replace('~', ' '));
					longer = word;
				}
				line = longer;
			}
			lines.add(line.replace('~', ' '));
		}
		label.setText(lines.size() == 1 ? lines.get(0) : "<html>" + String.join("<br>", lines) + "</html>");
	}

	private static String levels(TrainingPath.Step step)
	{
		int first = Experience.getLevelForXp(step.getFromXp());
		int last = Experience.getLevelForXp(step.getToXp()) - 1;
		return first >= last ? "level~" + first : "levels~" + first + "~to~" + last;
	}

	private static String title(TrainingPath.Step step)
	{
		if (step.getMethod() == null)
		{
			return "No method listed for " + levels(step);
		}
		return "Level " + Experience.getLevelForXp(step.getFromXp()) + " to "
			+ (step.getToXp() == PlanCalculator.MAX_XP ? "200M" : Experience.getLevelForXp(step.getToXp()))
			+ ": " + step.getMethod().getName();
	}

	private static JPanel stepView(TrainingPath.Step step)
	{
		JPanel view = new JPanel(new BorderLayout(4, 1));
		view.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		view.setBorder(new EmptyBorder(3, 6, 3, 6));
		JLabel title = new JLabel();
		title.setForeground(Color.WHITE);
		setText(title, title(step), STEP_TEXT_WIDTH);
		view.add(title, BorderLayout.NORTH);
		JLabel hours = new JLabel();
		view.add(hours, BorderLayout.WEST);
		if (step.getMethod() == null)
		{
			hours.setText("Not counted");
			hours.setForeground(WARNING);
			return view;
		}
		hours.setText(formatHours(step.getHours()));
		JLabel gp = new JLabel();
		setGpLabel(gp, "", step.getGp(), step.isGpMissing() ? gpMissing(step.getMethod()) : null);
		view.add(gp, BorderLayout.EAST);
		view.setToolTipText((step.getActions() < 0 ? ""
			: QuantityFormatter.formatNumber(step.getActions()) + " actions at ")
			+ QuantityFormatter.formatNumber(Math.round(step.getMethod().getXpPerHour())) + " XP/h");
		return view;
	}

	static String formatHours(double h)
	{
		if (Double.isNaN(h))
		{
			return "-";
		}
		if (h > 0 && h < 0.05)
		{
			return "<0.1 h";
		}
		if (h < 10)
		{
			return String.format(Locale.ROOT, "%.1f h", h);
		}
		return QuantityFormatter.formatNumber(Math.round(h)) + " h";
	}

	private static String taskText(int left, double hours)
	{
		if (left <= 0)
		{
			return "";
		}
		return "Task: " + QuantityFormatter.formatNumber(left) + " left" + (Double.isNaN(hours) ? ""
			: ", about " + BossPanel.formatSpan(Math.max(60_000L, Math.round(hours * 3_600_000))));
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

	private static String gpMissing(TrainingMethod method)
	{
		return method.isCostNotListed() ? "cost not listed" : "price missing";
	}

	private static void setGpLabel(JLabel label, String prefix, Long gp, String missing)
	{
		if (gp == null && missing != null)
		{
			label.setText(prefix + "GP: " + missing);
			label.setForeground(WARNING);
		}
		else if (gp == null)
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

	static String targetText(int target)
	{
		return target == 0 ? "" : target < 0 ? "200M" : String.valueOf(target);
	}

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
		private final JLabel task = new JLabel();
		private final JPanel details = new JPanel(new GridBagLayout());
		private final JPanel stepList = new JPanel(new GridBagLayout());
		private final JComboBox<Object> methodBox = new JComboBox<>();
		private final JTextField targetField = new JTextField();
		private final JLabel xpLeftLabel = new JLabel();
		private final JLabel rateLabel = new JLabel();
		private final JLabel ownRateLabel = new JLabel();
		private final JCheckBox useOwnRate = new JCheckBox("Plan with my rate");
		private final JLabel hoursLabel = new JLabel();
		private final JLabel actionsLabel = new JLabel();
		private final JLabel gpLabel = new JLabel();
		private final JLabel noteLabel = new JLabel();
		private int customTarget;
		private String picked;
		private boolean updating;
		private List<TrainingPath.Step> shownSteps = Collections.emptyList();

		SkillRow(Skill skill)
		{
			this.skill = skill;
			setLayout(new BorderLayout());
			setBorder(new EmptyBorder(0, 0, 4, 0));

			JPanel header = new JPanel(new BorderLayout(6, 2));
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
			task.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			header.add(task, BorderLayout.SOUTH);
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
					picked = entryName(methodBox.getSelectedItem());
					savePlan();
					refresh();
				}
			});
			methodBox.setRenderer(new MethodRenderer());
			methodBox.setMaximumRowCount(10);
			stepList.setOpaque(false);
			addRow(details, targetRow);
			addRow(details, methodBox);
			addRow(details, xpLeftLabel);
			addRow(details, stepList);
			addRow(details, rateLabel);
			addRow(details, ownRateLabel);
			useOwnRate.setOpaque(false);
			useOwnRate.addActionListener(e -> refresh());
			addRow(details, useOwnRate);
			addRow(details, hoursLabel);
			addRow(details, actionsLabel);
			addRow(details, gpLabel);
			addRow(details, noteLabel);
			details.setVisible(false);
			add(details, BorderLayout.CENTER);
			reloadMethods();
		}

		void setExpanded(boolean expanded)
		{
			details.setVisible(expanded);
			revalidate();
		}

		void setPlan(SavedPlans.Plan plan)
		{
			picked = plan.getMethod();
			customTarget = plan.getTarget();
			targetField.setText(targetText(customTarget));
			reloadMethods();
		}

		private void savePlan()
		{
			onPlan.accept(skill, new SavedPlans.Plan(picked, customTarget));
		}

		private String entryName(Object entry)
		{
			return entry instanceof TrainingPath.Choice ? ((TrainingPath.Choice) entry).name()
				: ((TrainingMethod) entry).getName();
		}

		private void applyTarget()
		{
			String text = targetField.getText();
			int parsed = text.trim().isEmpty() ? 0 : parseTarget(text);
			if (parsed == 0 && !text.trim().isEmpty())
			{
				targetField.setText(targetText(customTarget));
				return;
			}
			if (parsed != customTarget)
			{
				customTarget = parsed;
				savePlan();
				refresh();
			}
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
			List<TrainingMethod> methods = visibleMethods();
			updating = true;
			methodBox.removeAllItems();
			if (!methods.isEmpty())
			{
				for (TrainingPath.Choice choice : TrainingPath.Choice.values())
				{
					methodBox.addItem(choice);
				}
			}
			methods.forEach(methodBox::addItem);
			for (int i = 0; i < methodBox.getItemCount(); i++)
			{
				if (entryName(methodBox.getItemAt(i)).equals(picked))
				{
					methodBox.setSelectedIndex(i);
				}
			}
			updating = false;
		}

		PlanCalculator.SkillPlan update()
		{
			line(task, skill == Skill.SLAYER && xp != null ? taskText(slayerLeft, slayerHours) : "");
			Object selected = methodBox.getSelectedItem();
			methodBox.setToolTipText(selected == null ? null : selected.toString());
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
			boolean path = selected instanceof TrainingPath.Choice;
			TrainingMethod method = path ? null : (TrainingMethod) selected;
			Double own = rates.get(skill);
			if ((own == null || path) && useOwnRate.isSelected())
			{
				useOwnRate.setSelected(false);
			}
			useOwnRate.setEnabled(own != null && !path);
			useOwnRate.setText(path ? "My rate: pick a method first" : "Plan with my rate");
			useOwnRate.setToolTipText(path ? "Pick a single method in the list above to plan with your own XP rate"
				: "Work out the hours with your XP rate from this session");
			boolean usingOwn = useOwnRate.isSelected();
			PlanCalculator.SkillPlan plan = path
				? PlanCalculator.path(current, target, visibleMethods(), (TrainingPath.Choice) selected, price)
				: PlanCalculator.plan(current, target, method, price, usingOwn ? own : Double.NaN);

			name.setText(skill.getName() + "  " + Experience.getLevelForXp(current));
			String targetText = max ? "200M" : String.valueOf(targetLevel);
			String mark = plan.isNotCounted() ? "*" : "";
			String rowText = targetText + "  " + formatHours(plan.getHours()) + mark;
			right.setFont(name.getFont());
			right.setText(plan.getXpLeft() == 0 ? "Done (" + targetText + ")" : "→ " + rowText);
			if (isHeaderTooWide())
			{
				right.setText(rowText);
			}
			if (isHeaderTooWide())
			{
				right.setFont(FontManager.getRunescapeSmallFont());
				right.setText(targetText + " " + formatRate(plan.getHours()) + " h" + mark);
			}
			setDetails(plan, method, current, usingOwn ? own : null);
			return plan;
		}

		private boolean isHeaderTooWide()
		{
			return name.getPreferredSize().width + right.getPreferredSize().width > TEXT_WIDTH;
		}

		private void line(JLabel label, String text)
		{
			setText(label, text, TEXT_WIDTH);
		}

		private void showSteps(List<TrainingPath.Step> steps)
		{
			if (steps.equals(shownSteps))
			{
				return;
			}
			shownSteps = steps;
			stepList.removeAll();
			steps.forEach(s -> addRow(stepList, stepView(s)));
			stepList.setVisible(!steps.isEmpty());
		}

		private void setDetails(PlanCalculator.SkillPlan plan, TrainingMethod method, int current, Double usedOwnRate)
		{
			boolean path = method == null && methodBox.getItemCount() > 0;
			boolean done = plan != null && plan.getXpLeft() == 0;
			showSteps(plan != null && path ? plan.getSteps() : Collections.emptyList());
			line(rateLabel, "");
			line(hoursLabel, "");
			line(actionsLabel, "");
			gpLabel.setVisible(false);
			line(noteLabel, "");
			Double own = rates.get(skill);
			line(ownRateLabel, plan == null ? "" : "Your rate this session: "
				+ (own == null ? "-" : formatRate(own) + " XP/h"));
			ownRateLabel.setForeground(own == null ? ColorScheme.LIGHT_GRAY_COLOR : PROFIT);
			if (plan == null)
			{
				line(xpLeftLabel, "XP left: -");
				return;
			}
			line(xpLeftLabel, "XP: " + QuantityFormatter.formatNumber(current) + " left:~"
				+ QuantityFormatter.formatNumber(plan.getXpLeft()));
			if (done)
			{
				line(hoursLabel, "Target reached, nothing to do");
				return;
			}
			if (usedOwnRate != null)
			{
				line(rateLabel, "XP/h (yours): " + QuantityFormatter.formatNumber(Math.round(usedOwnRate)));
			}
			else if (method != null)
			{
				line(rateLabel, "XP/h: " + QuantityFormatter.formatNumber(Math.round(method.getXpPerHour())));
			}
			else if (!path)
			{
				line(rateLabel, "No method listed");
				return;
			}
			TrainingPath.Step gap = plan.isNotCounted() ? plan.getSteps().get(0) : null;
			boolean counted = !Double.isNaN(plan.getHours());
			String from = gap == null || !counted ? " left: "
				: " from level " + Experience.getLevelForXp(gap.getToXp()) + ": ";
			line(hoursLabel, "Hours" + from + formatHours(plan.getHours()));
			if (method == null && !path)
			{
				return;
			}
			gpLabel.setVisible(counted);
			setGpLabel(gpLabel, "", plan.getGp(), !plan.isGpMissing() ? null : path ? "not known" : gpMissing(method));
			if (path)
			{
				line(noteLabel, pathNote(plan));
				return;
			}
			line(actionsLabel, "Actions" + from + (plan.getActions() < 0 ? "-"
				: QuantityFormatter.formatNumber(plan.getActions())));
			String works = "Works from level " + method.getLevel();
			line(noteLabel, gap == null ? method.isMembers() ? "Members" : "Free-to-play"
				: counted ? works + ". Not counted: " + levels(gap) + "."
				: works + ". Nothing is counted before that.");
			noteLabel.setForeground(gap == null ? ColorScheme.LIGHT_GRAY_COLOR : WARNING);
		}

		private void addMissing(List<String> notes, String prefix, List<TrainingMethod> methods)
		{
			methods.stream().map(PlannerPanel::gpMissing).distinct().forEach(reason -> notes.add(prefix + reason + ": "
				+ methods.stream().filter(m -> gpMissing(m).equals(reason)).map(TrainingMethod::getName)
					.collect(Collectors.joining(", "))));
		}

		private String pathNote(PlanCalculator.SkillPlan plan)
		{
			noteLabel.setForeground(WARNING);
			List<String> notes = new ArrayList<>();
			List<TrainingMethod> missing = plan.getSteps().stream().filter(TrainingPath.Step::isGpMissing)
				.map(TrainingPath.Step::getMethod).collect(Collectors.toList());
			addMissing(notes, "GP not counted, ", missing);
			addMissing(notes, "Not compared, ", plan.getSkipped());
			return String.join("\n", notes);
		}
	}

	private static final class MethodRenderer extends DefaultListCellRenderer
	{
		@Override
		public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected,
			boolean focused)
		{
			String text = value == null ? "" : value.toString();
			super.getListCellRendererComponent(list, text, index, selected, focused);
			if (index >= 0)
			{
				setBorder(new EmptyBorder(3, 4, 3, 4));
				PlannerPanel.setText(this, text, STEP_TEXT_WIDTH);
			}
			setToolTipText(text);
			setVisible(true);
			return this;
		}
	}
}
