package com.feralenterprises.raccoon.playtest.r02.panel.bounties;

import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SearchField;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import javax.swing.JPanel;

final class BountyFilters extends JPanel implements HeightForWidth {
	private final SearchField search;
	private final RDropdown<String> status;

	BountyFilters(SearchField search, RDropdown<String> status) {
		super(null);
		setOpaque(false);
		this.search = search;
		this.status = status;
		add(search);
		add(status);
	}

	private boolean split(int w) { return w >= Math.max(185, status.requiredTextWidth()+98); }

	@Override public int heightForWidth(int w) {
		return split(w) ? Math.max(search.heightForWidth(w/2), status.heightForWidth(w/2))
			: search.heightForWidth(w)+4+status.heightForWidth(w);
	}

	@Override public void doLayout() {
		int w = getWidth(), h = getHeight();
		if (split(w)) {
			int right = Math.max(status.requiredTextWidth(), w/2-3);
			search.setBounds(0,0,w-right-4,h);
			status.setBounds(w-right,0,right,h);
		} else {
			search.setBounds(0,0,w,search.heightForWidth(w));
			status.setBounds(0,h-status.heightForWidth(w),w,status.heightForWidth(w));
		}
	}
}
