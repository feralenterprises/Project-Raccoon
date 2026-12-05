package com.feralenterprises.raccoon.pathfinder.nativebridge;
import java.util.*;
/** Minimal author-owned host doubles; not a RuneLite runtime or API signature qualification. */
public final class ObserverDoubles {
 private ObserverDoubles() { }
 public enum Skill { FIREMAKING, WOODCUTTING }
 public static final class InventoryID { public static final int INV=93, WORN=94; private InventoryID() { } }
 public static final class Player { public String getName() { return null; } }
 public static final class Item {
  private final int id, quantity;
  public Item(int id,int quantity) { this.id=id;this.quantity=quantity; }
  public int getId(){return id;} public int getQuantity(){return quantity;}
 }
 public static final class ItemContainer {
  private final Item[] items;
  public ItemContainer(Item...items){this.items=items;} public Item[] getItems(){return items;}
 }
 public static final class Client {
  public long account=7; public ItemContainer inventory, equipment;
  public EnumSet<net.runelite.api.WorldType> world=EnumSet.noneOf(net.runelite.api.WorldType.class);
  public long getAccountHash(){return account;} public Player getLocalPlayer(){return null;}
  public EnumSet<net.runelite.api.WorldType> getWorldType(){return world;}
  public int getRealSkillLevel(Skill s){return 1;} public int getSkillExperience(Skill s){return 0;}
  public ItemContainer getItemContainer(int id){return id==InventoryID.INV?inventory:equipment;}
 }
}
