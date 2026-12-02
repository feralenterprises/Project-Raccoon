package com.feralenterprises.raccoon.playtest.r02.host;
import java.awt.Rectangle;
import java.util.List;
public final class BankHeaderLayoutTests {
	public static void main(String[] args) {
		Rectangle h=new Rectangle(0,0,400,24), text=new Rectangle(90,0,220,24);
		Rectangle left=new Rectangle(0,0,45,24), right=new Rectangle(370,0,30,24);
		var p=BankHeaderLayout.place(h,text,List.of(left,right),new int[]{5,330},0,24,40,4);
		if(!p.isCompact()||p.compact.intersects(text)||p.compact.intersects(left)||p.compact.intersects(right))throw new AssertionError("compact layout");
		var two=BankHeaderLayout.place(h,new Rectangle(170,0,60,24),List.of(left,right),new int[]{50},0,24,40,4);
		if(two.none()||two.isCompact()||two.outfit.intersects(two.prePot))throw new AssertionError("two controls");
		var none=BankHeaderLayout.place(h,h,List.of(),new int[]{0},0,24,40,4);
		if(!none.none())throw new AssertionError("no room");
		System.out.println("BankHeaderLayoutTests: 3 passed");
	}
}
