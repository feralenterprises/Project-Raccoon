package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveTemplates;
import com.feralenterprises.raccoon.playtest.r02.objective.PersonalGoal;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** The same goal form serves Feral Files and the Current Activity shortcut. */
public final class PersonalGoalDialog {
	private PersonalGoalDialog() { }

	public static boolean supports(RouteContext context, String activity) { return !metrics(context, activity).isEmpty(); }

	private static List<PersonalGoal.Metric> metrics(RouteContext context, String activity) {
		if (activity == null) {
			List<PersonalGoal.Metric> all = new ArrayList<>(List.of(PersonalGoal.Metric.values()));
			if (subjects(PersonalGoal.Metric.BOSS_KILLS, context, null).isEmpty()) all.remove(PersonalGoal.Metric.BOSS_KILLS);
			return all;
		}
		if (ObjectiveTemplates.RAEUN.equals(activity))
			return List.of(PersonalGoal.Metric.RAEUN_TREASURE, PersonalGoal.Metric.RAEUN_LAPS, PersonalGoal.Metric.XP_GAIN);
		if (boss(activity) != null && context.registry().encounter(activity).isPresent()) return List.of(PersonalGoal.Metric.BOSS_KILLS);
		if (AccountSkills.ALL.contains(activity)) return List.of(PersonalGoal.Metric.XP_GAIN, PersonalGoal.Metric.SKILL_LEVEL);
		return List.of();
	}

	private static String boss(String activity) {
		for (String title : ObjectiveTemplates.PERSONAL_BOSSES)
			if (title.toLowerCase(Locale.ROOT).equals(activity)) return title;
		return null;
	}

	public static void create(Component parent, RouteContext context, String activity) {
		List<PersonalGoal.Metric> options = metrics(context, activity);
		if (options.isEmpty()) return;
		AccountScope account = context.snapshot().scope();
		JComboBox<String> metric = new JComboBox<>(options.stream().map(m -> m.label).toArray(String[]::new));
		JComboBox<String> subject = new JComboBox<>();
		JComboBox<String> duration = new JComboBox<>(new String[]{"Across logins", "This login"});
		JTextField name = new JTextField(18), target = new JTextField(12);
		JLabel targetLabel = new JLabel();
		Runnable selectMetric = () -> {
			PersonalGoal.Metric selected = options.get(metric.getSelectedIndex());
			subject.removeAllItems();
			List<String> subjects = subjects(selected, context, activity);
			for (String entry : subjects) subject.addItem(entry);
			subject.setEnabled(subjects.size() > 1);
			targetLabel.setText(selected == PersonalGoal.Metric.SKILL_LEVEL ? "Target level (2–99)" : "Target quantity");
		};
		metric.addActionListener(e -> selectMetric.run());
		selectMetric.run();
		JPanel form = new JPanel(new GridLayout(0, 1, 0, 3));
		field(form, "Goal type", metric);
		field(form, "Activity, boss or skill", subject);
		targetLabel.setLabelFor(target);
		form.add(targetLabel);
		form.add(target);
		field(form, "Track progress", duration);
		field(form, "Custom name (optional)", name);
		while (JOptionPane.showConfirmDialog(parent, form, "New personal goal", JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
			if (!account.equals(context.snapshot().scope())) return;
			PersonalGoal.Scope scope = duration.getSelectedIndex() == 0 ? PersonalGoal.Scope.PERSISTENT : PersonalGoal.Scope.LOGIN_SESSION;
			String choice = (String) subject.getSelectedItem();
			Map<String, String> params = Map.of("metric", options.get(metric.getSelectedIndex()).name(),
				"subject", choice == null ? "" : choice, "scope", scope.name(), "target", target.getText(), "name", name.getText());
			if (context.objectives().create(account, ObjectiveTemplates.PERSONAL, params)) return;
			JOptionPane.showMessageDialog(parent, "Check the target, name and available login session. The account's list may also be full.",
				"Goal could not be saved", JOptionPane.WARNING_MESSAGE);
		}
	}

	private static List<String> subjects(PersonalGoal.Metric metric, RouteContext context, String activity) {
		switch (metric) {
			case BOSS_KILLS:
				List<String> bosses = new ArrayList<>();
				for (String title : ObjectiveTemplates.PERSONAL_BOSSES) {
					String key = title.toLowerCase(Locale.ROOT);
					if ((activity == null || activity.equals(key)) && context.registry().encounter(key).isPresent()) bosses.add(title);
				}
				return bosses;
			case XP_GAIN:
			case SKILL_LEVEL:
				if (ObjectiveTemplates.RAEUN.equals(activity)) return List.of("Agility", "Thieving");
				if (activity != null && AccountSkills.ALL.contains(activity)) return List.of(displaySkill(activity));
				return AccountSkills.ALL.stream().map(PersonalGoalDialog::displaySkill).sorted().collect(java.util.stream.Collectors.toList());
			default:
				return List.of("Prison of Ræun");
		}
	}

	private static String displaySkill(String skill) { return Character.toUpperCase(skill.charAt(0)) + skill.substring(1); }

	public static void edit(Component parent, RouteContext context, ObjectiveProgress progress) {
		AccountScope account = context.snapshot().scope();
		boolean level = progress.objective.goal.metric == PersonalGoal.Metric.SKILL_LEVEL;
		JTextField name = new JTextField(progress.objective.title, 18);
		long currentTarget = progress.lines.get(0).need;
		JTextField target = new JTextField(Long.toString(level ? ObjectiveTemplates.levelForXp(currentTarget) : currentTarget), 12);
		JPanel form = new JPanel(new GridLayout(0, 1, 0, 3));
		field(form, "Goal name", name);
		field(form, level ? "Target level (2–99)" : "Target quantity", target);
		while (JOptionPane.showConfirmDialog(parent, form, "Edit personal goal", JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
			if (!account.equals(context.snapshot().scope())) return;
			if (context.objectives().editGoal(account, progress.objective.id, name.getText(), target.getText())) return;
			JOptionPane.showMessageDialog(parent, "Choose a valid target and a name for an active goal.",
				"Goal could not be updated", JOptionPane.WARNING_MESSAGE);
		}
	}

	private static void field(JPanel form, String text, Component input) {
		JLabel label = new JLabel(text);
		label.setLabelFor(input);
		form.add(label);
		form.add(input);
	}
}
