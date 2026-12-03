package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.ui.component.ItemSlots;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SearchField;
import com.feralenterprises.raccoon.ui.component.SegmentedSelector;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.model.DataState;
import com.feralenterprises.raccoon.ui.model.ItemStack;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.JList;
import javax.swing.SwingUtilities;

/** The shared text painters and their layout use the same rows at supported sidebar widths. */
public final class TypographyLayoutTests {
	private static final String LONG = "Enhanced crystal weapon seed and additional equipment requirements";

	private TypographyLayoutTests() { }

	public static void run(BiConsumer<String, Boolean> check) throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			UiContext ui = TypographyPreferencesTests.approvedUi();
			for (TextScale size : TextScale.values()) for (boolean bold : List.of(false, true)) {
				ui.setTypography(size, bold);
				for (int width : new int[] {225, 263, 280}) {
					matrix(ui, width, size + " / " + (bold ? "Bold" : "Regular") + " / " + width, check);
				}
			}
		});
	}

	private static void matrix(UiContext ui, int width, String key, BiConsumer<String, Boolean> check) {
		RDropdown<String> options = new RDropdown<>(ui, "Equipment", List.of(LONG, "All"), value -> value, null);
		SearchField search = new SearchField(ui, LONG, value -> { });
		TextBlock label = new TextBlock(ui, LONG, FontRole.BODY, Tone.TEXT);
		RButton action = new RButton(ui, "Review " + LONG);
		SegmentedSelector selector = new SegmentedSelector(ui, LONG, "Combat and Tracking", "Quests & Diaries");
		StackPanel pane = new StackPanel(4);
		for (Component component : List.of(options, search, label, action, selector)) pane.add(component);
		int tall = pane.heightForWidth(width);
		pane.setSize(width, tall);
		pane.doLayout();
		options.doLayout();
		selector.setSize(460, selector.heightForWidth(460));
		int resized = selector.heightForWidth(width);
		selector.setSize(width, resized);
		Rectangle last = selector.cell(2, width);
		check.accept(key + ": selector measures the incoming width and retains every cell", last.y + last.height == resized);

		FontMetrics font = ui.metrics(FontRole.BODY);
		int lines = TextWrap.wrap(LONG, font, width - 30).size();
		check.accept(key + ": dropdown reserves arrow width and grows for all selected text",
			lines > 1 && options.getHeight() >= lines * font.getHeight() + 12);
		Component row = options.getRenderer().getListCellRendererComponent(new JList<String>(), LONG, 0, false, false);
		check.accept(key + ": popup label wraps within list width", row.getPreferredSize().width < width
			&& row.getPreferredSize().height > font.getHeight() + 4);

		check.accept(key + ": label, action and search rows grow within their allocations", List.of(label, action, search).stream()
			.allMatch(component -> component.getWidth() == width
				&& component.getHeight() >= ((HeightForWidth) component).heightForWidth(width)));
		int searchHeight = search.getHeight();
		search.setText("typed query");
		check.accept(key + ": search retains a readable editable line", search.heightForWidth(width) < searchHeight
			&& search.heightForWidth(width) >= font.getHeight());

		// Fractional scaling on a 1440p render surface. Draw at the same logical sidebar width as layout.
		BufferedImage image = new BufferedImage((int) Math.ceil(width * 1.5), 1440, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.scale(1.5, 1.5);
			options.paint(graphics);
			int lastLineTop = (options.getHeight() - lines * font.getHeight()) / 2 + (lines - 1) * font.getHeight();
			check.accept(key + ": final selected-label line paints at 150% on a 1440px surface",
				pixel(image, 7, lastLineTop, width - 16, lastLineTop + font.getHeight(), 0xf3e5c9));
			ItemStack item = new ItemStack(995, 99_999, "Coins");
			Rectangle slot = new Rectangle(12, 430, 36, 32);
			ItemSlots.paintItem(graphics, ui, item, slot, DataState.ACTIVE, true, () -> { });
			FontMetrics quantity = graphics.getFontMetrics(ui.font(FontRole.QUANTITY));
			check.accept(key + ": fixed native quantity font fits the item slot and paints",
				quantity.getHeight() < slot.height && quantity.stringWidth(ItemSlots.quantityText(item.quantity())) < slot.width
					&& pixel(image, slot.x, slot.y, slot.x + slot.width, slot.y + slot.height, 0xffff00));
		} finally {
			graphics.dispose();
		}
	}

	private static boolean pixel(BufferedImage image, int left, int top, int right, int bottom, int color) {
		for (int y = (int) Math.ceil(top * 1.5); y < bottom * 1.5; y++) {
			for (int x = (int) Math.ceil(left * 1.5); x < right * 1.5; x++) {
				if ((image.getRGB(x, y) & 0xffffff) == color) return true;
			}
		}
		return false;
	}
}
