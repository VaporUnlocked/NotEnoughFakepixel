package com.nef.notenoughfakepixel.items;

import com.nef.notenoughfakepixel.config.ClientConfig;
import com.nef.notenoughfakepixel.env.registers.RegisterEvents;
import com.nef.notenoughfakepixel.features.skyblock.dungeons.TerminalSolver;
import com.nef.notenoughfakepixel.items.ItemCatalog.Entry;
import com.nef.notenoughfakepixel.items.ItemCatalog.Part;
import com.nef.notenoughfakepixel.mixin.HandledScreenAccessor;
import com.nef.notenoughfakepixel.mixin.RecipeBookScreenAccessor;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import static com.mojang.blaze3d.platform.InputConstants.*;
import static com.nef.notenoughfakepixel.serverdata.SkyblockData.isSkyblock;

@RegisterEvents
public final class ItemBrowser implements ClientModInitializer {
    @Override public void onInitializeClient() {
        ItemCatalog.preload();
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (screen instanceof InventoryScreen || screen instanceof ContainerScreen) {
                new Panel(screen, false).attach();
            }
        });
    }

    public static void open(String mode, String query) {
        Minecraft mc = Minecraft.getInstance();
        Screen parent = mc.gui.screen();
        if (parent instanceof net.minecraft.client.gui.screens.ChatScreen) parent = null;
        mc.gui.setScreen(new BrowserScreen(parent, mode, query));
    }

    private static final class BrowserScreen extends Screen {
        private final Screen parent;
        private final String mode, query;
        private Panel panel;
        BrowserScreen(Screen parent, String mode, String query) {
            super(Component.literal("SkyBlock Item List"));
            this.parent = parent;
            this.mode = mode;
            this.query = query;
        }
        @Override protected void init() {
            if (panel == null) {
                panel = new Panel(this, true);
                panel.search.setValue(query);
                if (!mode.equals("items") && !query.isBlank() && !panel.results.isEmpty()) {
                    panel.select(panel.results.getFirst(), mode.equals("uses"));
                } else panel.search.setFocused(true);
            }
            panel.attach();
        }
        @Override public void onClose() { minecraft.gui.setScreen(parent); }
        @Override public boolean isPauseScreen() { return false; }
    }

    private record Box(int x, int y, int w, int h) {
        boolean over(double mx, double my) { return x <= mx && mx < x+w && y <= my && my < y+h; }
        int mid() { return x + w/2; }
        int end() { return y + h; }
    }
    private record View(Entry item, boolean uses, int index) {}
    private record Hit(Box box, Part part) {}
    private static final class Panel {
        static final int CELL=20, FG=0xffe4ecf5, SUB=0xffaabdd0, GOLD=0xffffcf76, ACCENT=0xff79ebd4;
        static final int PANEL=0xf6161e2c, BORDER=0xff41536b, BUTTON=0xff27364a, HOVER=0xff3f5972;
        private final Minecraft mc = Minecraft.getInstance();
        private final Font font = mc.font;
        private final ItemCatalog catalog = ItemCatalog.get();
        private final Screen screen;
        private final boolean standalone;
        private final EditBox search;
        private List<Entry> results = catalog.filter("");
        private final Deque<View> history = new ArrayDeque<>();
        private final List<Hit> cells = new ArrayList<>();
        private View view;
        private Box list, detail, prev, next, back, mode, prior, following, close, expand;
        private int page, capacity = 1, mx, my;
        private int captured = -1;
        private boolean expanded;

        Panel(Screen screen, boolean standalone) {
            this.screen=screen;
            this.standalone=standalone;
            this.search = new EditBox(font, 0, 0, 100, 16, Component.literal("Find a SkyBlock item"));
            search.setMaxLength(96);
            search.setHint(Component.literal("Search"));
            search.setResponder(text -> { results=catalog.filter(text); page=0; });
        }
        void attach() {
            ScreenEvents.afterExtract(screen).register((s,g,x,y,delta) -> render(g,x,y,delta));
            ScreenMouseEvents.allowMouseClick(screen).register((s,e) -> {
                if (!active()) return true;
                boolean consumed = click(e);
                if (consumed) captured=e.button();
                return !consumed;
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s,e) -> {
                if (captured != e.button()) return true;
                captured=-1;
                search.mouseReleased(e);
                return false;
            });
            ScreenMouseEvents.allowMouseDrag(screen).register((s,e,dx,dy) -> {
                if (captured != e.button()) return true;
                if (search.isFocused()) search.mouseDragged(e,dx,dy);
                return false;
            });
            ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,dx,dy) -> {
                if (!active() || dy==0) return true;
                if (over(detail,x,y)) changeRecipe(dy<0 ? 1 : -1);
                else if (over(list,x,y)) changePage(dy<0 ? 1 : -1);
                else return !modal();
                return false;
            });
            ScreenKeyboardEvents.allowKeyPress(screen).register((s,e) -> !active() || !key(e));
            ScreenKeyboardEvents.allowCharType(screen).register((s,e) -> {
                if (!active() || !search.isFocused()) return true;
                search.charTyped(e);
                return false;
            });
        }
        private boolean modal() { return standalone || expanded || view!=null; }
        private boolean active() {
            if (mc.gui.screen()!=screen) return false;
            if (standalone) return true;
            var options = ClientConfig.configuration().itemList;
            if (!options.enabled) return false;
            if (screen instanceof InventoryScreen) return true;
            return options.chests && isSkyblock() && screen instanceof ContainerScreen chest
                    && !TerminalSolver.INSTANCE.custom(mc,chest);
        }
        private int pages() { return Math.max(1,(results.size()+capacity-1)/capacity); }
        private void changePage(int step) { page=Math.floorMod(page+step,pages()); }
        private void changeRecipe(int step) {
            if (view==null) return;
            int size=view.item.pages(view.uses).size();
            if (size>0) view=new View(view.item,view.uses,Math.floorMod(view.index+step,size));
        }
        private void select(Entry item, boolean uses) {
            if (view!=null && (item!=view.item || uses!=view.uses)) {
                if (history.size()>=64) history.removeLast();
                history.push(view);
            }
            view=new View(item,uses,0);
            search.setFocused(false);
        }
        private void leave() {
            if (view!=null) view=history.pollFirst();
            else if (expanded) expanded=false;
            else if (standalone) screen.onClose();
        }
        private static boolean over(Box box,double x,double y) { return box!=null && box.over(x,y); }
        private Entry hovered(double x,double y) {
            for (var hit: cells) if (hit.box.over(x,y)) return hit.part.item();
            return null;
        }
        private boolean key(KeyEvent event) {
            int key=event.key();
            if (event.isEscape()) {
                if (search.isFocused() && !standalone) { search.setFocused(false); return true; }
                if (modal()) { leave(); return true; }
                return false;
            }
            if (search.isFocused()) {
                if (key==KEY_RETURN || key==KEY_NUMPADENTER) {
                    if (!results.isEmpty()) select(results.getFirst(),false);
                } else search.keyPressed(event);
                return true;
            }
            if (key==KEY_BACKSPACE && modal()) { leave(); return true; }
            if (view!=null && (key==KEY_RIGHT || key==KEY_LEFT)) { changeRecipe(key==KEY_RIGHT?1:-1); return true; }
            if ((key==KEY_R || key==KEY_U) && !event.hasControlDown() && ClientConfig.configuration().itemList.hotkeys) {
                double x=mc.mouseHandler.getScaledXPos(mc.getWindow()), y=mc.mouseHandler.getScaledYPos(mc.getWindow());
                Entry entry=hovered(x,y);
                if (entry==null && !modal() && screen instanceof HandledScreenAccessor access) {
                    var slot=access.nef$slotAt(x,y);
                    if (slot!=null) entry=catalog.fromStack(slot.getItem());
                }
                if (entry!=null) { select(entry,key==KEY_U); return true; }
            }
            if (event.hasControlDown() && key==KEY_F) {
                if (list==null) expanded=true;
                search.setFocused(true);
                return true;
            }
            if (modal() && mc.options.keyInventory.matches(event)) {
                history.clear(); view=null; expanded=false;
                if (standalone) screen.onClose();
                return true;
            }
            return modal();
        }
        private boolean click(MouseButtonEvent e) {
            double x=e.x(), y=e.y();
            boolean left=e.button()==MOUSE_BUTTON_LEFT, right=e.button()==MOUSE_BUTTON_RIGHT;
            if (over(list,x,y) && search.isMouseOver(x,y)) {
                if (right) search.setValue("");
                search.setFocused(true);
                if (left) search.mouseClicked(e,false);
                return true;
            }
            search.setFocused(false);
            if (left && over(expand,x,y)) { expanded=true; search.setFocused(true); return true; }
            if (left && over(close,x,y)) {
                history.clear(); view=null; expanded=false;
                if (standalone) screen.onClose();
                return true;
            }
            if (left && over(back,x,y)) { leave(); return true; }
            if (view!=null && left && over(mode,x,y)) { view=new View(view.item,!view.uses,0); return true; }
            if (left && over(prev,x,y)) { changePage(-1); return true; }
            if (left && over(next,x,y)) { changePage(1); return true; }
            if (left && over(prior,x,y)) { changeRecipe(-1); return true; }
            if (left && over(following,x,y)) { changeRecipe(1); return true; }
            Entry item=hovered(x,y);
            if (item!=null && (left || right)) { select(item,right); return true; }
            if (over(list,x,y) || over(detail,x,y) || over(expand,x,y)) return true;
            if (modal()) { if (left) leave(); return true; }
            return false;
        }
        private void background(GuiGraphicsExtractor g, Box box) {
            g.fill(box.x,box.y,box.x+box.w,box.end(),PANEL);
            g.outline(box.x,box.y,box.w,box.h,BORDER);
        }
        private void button(GuiGraphicsExtractor g, Box b, String text) {
            boolean hover=b.over(mx,my);
            g.fill(b.x,b.y,b.x+b.w,b.end(),hover?HOVER:BUTTON);
            g.centeredText(font,text,b.mid(),b.y+(b.h-8)/2,hover?ACCENT:FG);
        }
        private String fit(String text,int width) {
            if (font.width(text)<=width) return text;
            return font.plainSubstrByWidth(text,Math.max(1,width-10))+"…";
        }
        private void render(GuiGraphicsExtractor g,int x,int y,float delta) {
            if (!active()) return;
            mx=x; my=y; cells.clear();
            list=detail=prev=next=prior=following=mode=back=close=expand=null;
            int width=screen.width,height=screen.height;
            int columns, rows, left;
            int panelHeight=Math.min(300,height-12), top=(height-panelHeight)/2;
            g.nextStratum();
            if (modal()) {
                g.fill(0,0,width,height,0x9907111b);
                int panelWidth=view!=null?196:0;
                columns=Math.min(12,Math.max(3,(width-panelWidth-24)/CELL));
                left=(width-panelWidth-columns*CELL-12)/2;
                if (view!=null) {
                    detail=new Box(left,top,190,panelHeight);
                    left+=panelWidth;
                }
            } else {
                var access=(HandledScreenAccessor)screen;
                left=access.nef$left()+access.nef$backgroundWidth()+5;
                if (screen instanceof InventoryScreen && ((RecipeBookScreenAccessor)screen).nef$recipeBook().isVisible()) left+=27;
                columns=Math.min(8,(width-left-15)/CELL);
                if (columns<4) {
                    expand=new Box(width-52,4,48,16);
                    button(g,expand,"Items");
                    return;
                }
            }
            list=new Box(left,top,columns*CELL+12,panelHeight);
            background(g,list);
            g.text(font,"Item List",left+7,top+7,ACCENT);
            if (modal()) {
                close=new Box(left+list.w-20,top+4,16,14);
                button(g,close,"x");
            } else {
                String count=String.valueOf(results.size());
                if (list.w>font.width(count)+64) g.text(font,count,left+list.w-6-font.width(count),top+7,SUB);
            }
            search.setX(left+6); search.setY(top+22);
            if (search.getWidth()!=list.w-12) {
                int cursor=search.getCursorPosition();
                search.setWidth(list.w-12);
                search.setCursorPosition(0);
                search.setCursorPosition(cursor);
            }
            search.extractRenderState(g,x,y,delta);
            rows=Math.max(1,(panelHeight-68)/CELL);
            capacity=columns*rows;
            page=Math.min(page,pages()-1);
            for (int i=0;i<capacity;i++) {
                int at=page*capacity+i;
                if (at>=results.size()) break;
                cell(g,new Part(results.get(at),"1"),left+6+i%columns*CELL,top+43+i/columns*CELL,CELL);
            }
            if (results.isEmpty()) g.centeredText(font,"No matches",list.mid(),top+55,SUB);
            prev=new Box(left+5,list.end()-20,15,15);
            next=new Box(left+list.w-20,prev.y,15,15);
            button(g,prev,"<"); button(g,next,">");
            g.centeredText(font,(page+1)+"/"+pages(),list.mid(),prev.y+4,FG);
            if (detail!=null) renderRecipe(g);
            for (var hit:cells) {
                if (!hit.box.over(x,y)) continue;
                var part=hit.part;
                Entry item=part.item();
                var tips=new ArrayList<Component>();
                tips.add(Component.literal(item.label + (part.amount().equals("1")?"":"§f × "+part.amount())));
                for (String stat : item.stats) tips.add(Component.literal("§7"+stat.replace(": ",": §b")));
                tips.add(Component.literal("§8"+item.id));
                tips.add(Component.literal("§bLeft §7Recipes ("+item.pages(false).size()+")   §bRight §7Uses ("+item.pages(true).size()+")"));
                // Fabric's afterExtract event runs after vanilla has flushed deferred tooltips.
                var lines=tips.stream().flatMap(tip -> font.split(tip, Math.min(230,width-30)).stream())
                        .map(ClientTooltipComponent::create).toList();
                g.nextStratum();
                g.tooltip(font,lines,x,y,DefaultTooltipPositioner.INSTANCE,null,true);
                break;
            }
        }
        private void cell(GuiGraphicsExtractor g, Part part,int x,int y,int size) {
            var box=new Box(x,y,size-1,size-1);
            boolean hover=box.over(mx,my);
            g.fill(x,y,x+box.w,box.end(),hover?HOVER:0xff202d40);
            Entry item=part.item();
            if (item==null) return;
            if (view!=null && item==view.item) g.outline(x,y,box.w,box.h,ACCENT);
            cells.add(new Hit(box,part));
            var icon=item.stack();
            if (item.icon.equals("player_head") && !icon.has(DataComponents.PROFILE)) {
                // Keep custom items distinguishable while offline or waiting for a head.
                int color=0xff253047 | (item.id.hashCode() & 0x005f5f5f);
                g.fill(box.mid()-8,y+box.h/2-8,box.mid()+8,y+box.h/2+8,color);
                g.centeredText(font,font.plainSubstrByWidth(item.name,14),box.mid(),y+box.h/2-4,FG);
            } else g.item(icon,box.mid()-8,y+box.h/2-8);
            if (!part.amount().equals("1")) {
                String amount=part.amount();
                if (amount.matches("[0-9]{5,}")) {
                    long n=Long.parseLong(amount);
                    amount=n>=1_000_000 ? n/1_000_000+"M" : n/1000+"k";
                }
                g.text(font,amount,x+box.w-font.width(amount)-1,box.end()-8,FG);
            }
        }
        private void renderRecipe(GuiGraphicsExtractor g) {
            int l=detail.x,t=detail.y;
            background(g,detail);
            back=new Box(l+6,t+5,44,15);
            mode=new Box(l+112,t+5,72,15);
            button(g,back,"< Back"); button(g,mode,view.uses?"Recipes":"Uses");
            g.centeredText(font,fit(view.item.label,178),detail.mid(),t+29,FG);
            var recipes=view.item.pages(view.uses);
            if (recipes.isEmpty()) {
                g.centeredText(font,view.uses?"No known uses":"No recipe in catalog",detail.mid(),t+69,SUB);
                g.centeredText(font,"Try "+(view.uses?"Recipes":"Uses")+" above",detail.mid(),t+85,ACCENT);
                return;
            }
            var recipe=recipes.get(view.index);
            g.centeredText(font,(view.uses?"Used in  /  ":"")+recipe.type(),detail.mid(),t+44,GOLD);
            int gridY=t+62;
            for (int i=0;i<9;i++) {
                Part input=i<recipe.ingredients().size()?recipe.ingredients().get(i):new Part(null,"");
                cell(g,input,l+15+(i%3)*26,gridY+(i/3)*26,26);
            }
            g.centeredText(font,"→",l+110,gridY+35,ACCENT);
            cell(g,recipe.output(),l+131,gridY+23,32);
            String result=recipe.output().item().name;
            if (!recipe.output().amount().equals("1")) result=recipe.output().amount()+" × "+result;
            g.centeredText(font,fit(result,180),detail.mid(),t+147,FG);
            int line=t+162;
            if (!recipe.detail().isBlank()) {
                g.centeredText(font,fit(recipe.detail(),178),detail.mid(),line,SUB);
                line+=13;
            }
            var amounts=new LinkedHashMap<Entry,String>();
            for (var part : recipe.ingredients()) if (part.item()!=null)
                amounts.merge(part.item(),part.amount(),(a,b) -> {
                    try { return Long.toString(Long.parseLong(a)+Long.parseLong(b)); }
                    catch (NumberFormatException unused) { return a+" + "+b; }
                });
            int available=(detail.end()-43-line)/12;
            int remaining=amounts.size();
            for (var entry : amounts.entrySet()) {
                if (available<=0) break;
                String text=entry.getValue()+" × "+entry.getKey().name;
                if (available==1 && remaining>1) text="+"+remaining+" more in grid";
                g.text(font,fit(text,170),l+10,line,SUB);
                line+=12; --available; --remaining;
            }
            if (detail.end()-42>=line) g.centeredText(font,"Click an ingredient to explore",detail.mid(),detail.end()-42,SUB);
            prior=new Box(l+6,detail.end()-23,23,17);
            following=new Box(l+161,prior.y,23,17);
            button(g,prior,"<"); button(g,following,">");
            g.centeredText(font,(view.index+1)+" / "+recipes.size(),detail.mid(),prior.y+4,FG);
        }
    }
}
