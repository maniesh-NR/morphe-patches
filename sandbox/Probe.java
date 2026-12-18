package test.morphe;
import java.nio.charset.StandardCharsets;
import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.os.Bundle;
import java.util.*;
import java.util.regex.*;
public class Probe extends Activity {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 @Override public void onCreate(Bundle state){
 super.onCreate(state);
 try {
 LinearLayout root=new LinearLayout(this);
 setContentView(root);
 LinearLayout controlsLayout=new LinearLayout(this);
 root.addView(controlsLayout,300,200);
 controlsLayout.setPadding(7,3,8,4);
 final int BAR_HEIGHT=56;
              {
                final int start = controlsLayout.getPaddingStart();
                final int top = controlsLayout.getPaddingTop();
                final int end = controlsLayout.getPaddingEnd();
                final int bottom = controlsLayout.getPaddingBottom();
                ViewGroup.LayoutParams params = controlsLayout.getLayoutParams();
                params.height = ViewGroup.LayoutParams.MATCH_PARENT;
                controlsLayout.setLayoutParams(params);
                controlsLayout.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> {
                    final int videoHeight = Math.max(0, b - t - BAR_HEIGHT);
                    if (b - t == ob - ot && view.getPaddingTop() == top + videoHeight) return;
                    // InsetDrawable replaces the view padding, so restore it after the background.
                    view.setBackground(new InsetDrawable(
                            new ColorDrawable(Color.BLACK), 0, videoHeight, 0, 0));
                    view.setPaddingRelative(start, top + videoHeight, end, bottom);
                });
            }


 for(int height:new int[]{200,240,150,56,320}){
 controlsLayout.measure(View.MeasureSpec.makeMeasureSpec(300,1073741824),View.MeasureSpec.makeMeasureSpec(height,1073741824));
 controlsLayout.layout(0,0,300,height);
 android.util.Log.i("Checks","padding="+controlsLayout.getPaddingLeft()+","+controlsLayout.getPaddingTop()+","+controlsLayout.getPaddingRight()+","+controlsLayout.getPaddingBottom()+" expectedTop="+(height-53));
 check(controlsLayout.getPaddingTop()==height-53);
 check(controlsLayout.getPaddingLeft()==7 && controlsLayout.getPaddingRight()==8 && controlsLayout.getPaddingBottom()==4);
 }
 LayoutChecks.headers(this);
 LayoutChecks.footer(controlsLayout);
 LayoutChecks.gestures(controlsLayout);
 LayoutChecks.main(new String[0]);
 NavigationChecks.main(new String[0]);
 var prefs=getSharedPreferences("probe",0);
 if(getIntent().getBooleanExtra("read",false)){
 check("history,Home,downloads".equals(prefs.getString("order","")));
 NavigationChecks.NAVIGATION_BUTTONS_ORDER=Arrays.asList(prefs.getString("order","").split(","));
 NavigationChecks.SHOW_HISTORY_BUTTON=NavigationChecks.SHOW_DOWNLOADS_BUTTON=true;
 NavigationChecks.SHOW_SEARCH_BUTTON=NavigationChecks.SHOW_SETTINGS_BUTTON=NavigationChecks.SHOW_WATCH_LATER_BUTTON=false;
 check(NavigationChecks.getPivotBarRendererList(Arrays.asList("Home","FElibrary")).equals(Arrays.asList("history","Home","downloads","FElibrary")));
 }else check(prefs.edit().putString("order","history,Home,downloads").commit());
 android.util.Log.i("Checks","PASS "+getIntent().getBooleanExtra("read",false));
 }catch(Throwable t){android.util.Log.e("Checks","FAIL",t);}
 }
}
 class NavigationChecks {
public enum NavigationButton {
        HOME("PIVOT_HOME", "TAB_HOME_CAIRO"),
        SHORTS("TAB_SHORTS", "TAB_SHORTS_CAIRO"),
        /**
         * Create new video tab.
         * This tab will never be in a selected state, even if the Create video UI is on screen.
         */
        CREATE(
                "CREATION_TAB_LARGE",
                "CREATION_TAB_LARGE_CAIRO",
                // Newer layout, where the tab is a regular tab next to the 'You' tab.
                "ADD_CIRCLE_OUTLINE"
        ),
        /**
         * Only shown when 'Show Search' is turned on.
         */
        SEARCH("SEARCH", "SEARCH_BOLD", "SEARCH_CAIRO"),
        /**
         * Only shown when 'Show Settings' is turned on.
         */
        SETTINGS("SETTINGS", "SETTINGS_CAIRO"),
        /**
         * Only shown when 'Show Watch later' is turned on.
         */
        WATCH_LATER("WATCH_LATER", "WATCH_LATER_FILLED", "WATCH_LATER_CAIRO"),
        DOWNLOADS("OFFLINE_DOWNLOAD", "OFFLINE_DOWNLOAD_CAIRO", "YT_FILL_DOWNLOAD_24"),
        HISTORY("WATCH_HISTORY", "WATCH_HISTORY_CAIRO"),
        /**
         * Only shown when 'Show Series in navigation bar' is turned on.
         */
        SERIES("PLAYLISTS"),
        SUBSCRIPTIONS("PIVOT_SUBSCRIPTIONS", "TAB_SUBSCRIPTIONS_CAIRO"),
        /**
         * Notifications tab.  Only present when
         * {@link Settings#SWAP_CREATE_WITH_NOTIFICATIONS_BUTTON} is active.
         */
        NOTIFICATIONS("TAB_ACTIVITY", "TAB_ACTIVITY_CAIRO"),
        /**
         * Library tab, including if the user is in incognito mode or when logged out.
         */
        LIBRARY(
                // Modern library tab with 'You' layout.
                // The hooked YT code does not use an enum, and a dummy name is used here.
                "YOU_LIBRARY_DUMMY_PLACEHOLDER_NAME",
                // User is logged out.
                "ACCOUNT_CIRCLE",
                "ACCOUNT_CIRCLE_CAIRO",
                // User is logged in with incognito mode enabled.
                "INCOGNITO_CIRCLE",
                "INCOGNITO_CAIRO",
                // Old library tab (pre 'You' layout), only present when version spoofing.
                "VIDEO_LIBRARY_WHITE",
                // 'You' library tab that is sometimes momentarily loaded.
                // This might be a temporary tab while the user profile photo is loading,
                // but its exact purpose is not entirely clear.
                "PIVOT_LIBRARY"
        );

        boolean closesSearch() {
            return this == HOME || this == SHORTS || this == SUBSCRIPTIONS
                    || this == NOTIFICATIONS || this == SERIES || this == WATCH_LATER
                    || this == DOWNLOADS || this == HISTORY || this == LIBRARY;
        }        public final List<String> ytEnumNames;

        NavigationButton(String... ytEnumNames) {
            this.ytEnumNames = Arrays.asList(ytEnumNames);
        }
    }

static class ClassicSubscriptionsLayoutPatch {
 static final String LIBRARY_BROWSE_ID="FElibrary";
 static class PivotBarItemInfo {String i,l; PivotBarItemInfo(String a,String b){i=a;l=b;} String id(){return i;} String label(){return l;}}
 static PivotBarItemInfo getPivotBarItemInfo(Object o){return o==null?null:new PivotBarItemInfo(o.toString(),o.toString());}
 static int indexOfLibraryButton(List<Object> list) {
        for (int i = 0, size = list.size(); i < size; i++) {
            PivotBarItemInfo info = getPivotBarItemInfo(list.get(i));
            if (info != null && LIBRARY_BROWSE_ID.equals(info.id())) {
                return i;
            }
        }
        return list.size();
    }
}
static class ButtonsOrder {
 static void discover(Object a,Object b,String id,String label) {found.add(id);}
 public static <T> List<String> sort(List<T> items, String[] ids, List<String> order) {
        List<Integer> positions = new ArrayList<>(ids.length);
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] != null && order.contains(ids[i])) {
                positions.add(i);
            }
        }

        List<String> sortedIds = new ArrayList<>(Arrays.asList(ids));
        if (!positions.isEmpty()) {
            List<Integer> sortedPositions = new ArrayList<>(positions);
            sortedPositions.sort(Comparator.comparingInt(i -> order.indexOf(ids[i])));

            List<T> original = new ArrayList<>(items);
            for (int i = 0, count = positions.size(); i < count; i++) {
                items.set(positions.get(i), original.get(sortedPositions.get(i)));
                sortedIds.set(positions.get(i), ids[sortedPositions.get(i)]);
            }
        }

        sortedIds.removeIf(Objects::isNull);
        return sortedIds;
    }
}
static class Settings {static Object NAVIGATION_BUTTONS_DISCOVERED;}
static Object discoveredNavigationButtons;
static List<String> navigationButtons,NAVIGATION_BUTTONS_ORDER,found=new ArrayList<>();
static boolean SHOW_SEARCH_BUTTON,SHOW_SETTINGS_BUTTON,SHOW_HISTORY_BUTTON,SHOW_DOWNLOADS_BUTTON,SHOW_WATCH_LATER_BUTTON;
static Object pivotBarRenderer="search",pivotBarSettingsRenderer="settings",pivotBarHistoryRenderer="history",pivotBarDownloadsRenderer="downloads",pivotBarWatchLaterRenderer="watch";
public static List<Object> getPivotBarRendererList(List<Object> list) {
        if (list == null || list.isEmpty()) return list;

        List<Object> newList = new ArrayList<>(list);

        // The buttons added by Morphe are before You, unless a navigation buttons order is set.
        int index = ClassicSubscriptionsLayoutPatch.indexOfLibraryButton(newList);
        if (SHOW_WATCH_LATER_BUTTON && pivotBarWatchLaterRenderer != null) {
            newList.add(index++, pivotBarWatchLaterRenderer);
        }
        if (SHOW_DOWNLOADS_BUTTON && pivotBarDownloadsRenderer != null) {
            newList.add(index++, pivotBarDownloadsRenderer);
        }
        if (SHOW_HISTORY_BUTTON && pivotBarHistoryRenderer != null) {
            newList.add(index++, pivotBarHistoryRenderer);
        }
        if (SHOW_SEARCH_BUTTON && pivotBarRenderer != null) {
            newList.add(index++, pivotBarRenderer);
        }
        if (SHOW_SETTINGS_BUTTON && pivotBarSettingsRenderer != null) {
            newList.add(index, pivotBarSettingsRenderer);
        }

        String[] ids = new String[newList.size()];
        for (int i = 0; i < ids.length; i++) {
            var info = ClassicSubscriptionsLayoutPatch.getPivotBarItemInfo(newList.get(i));
            if (info == null || info.id().isEmpty()) continue;

            ids[i] = info.id();
            ButtonsOrder.discover(Settings.NAVIGATION_BUTTONS_DISCOVERED, discoveredNavigationButtons, info.id(), info.label());
        }

        navigationButtons = ButtonsOrder.sort(newList, ids, NAVIGATION_BUTTONS_ORDER);

        return newList;
    }
static void check(boolean b){if(!b)throw new AssertionError();}
public static void main(String[] args){
 check(getPivotBarRendererList(null)==null);
 check(getPivotBarRendererList(Arrays.asList()).isEmpty());
 Set<String> icons=new HashSet<>();
 for(var b: NavigationButton.values())for(var s:b.ytEnumNames)check(icons.add(s));
 for(var b:Arrays.asList(NavigationButton.HISTORY, NavigationButton.DOWNLOADS,NavigationButton.WATCH_LATER))check(b.closesSearch());
 check(!NavigationButton.SEARCH.closesSearch()&&!NavigationButton.SETTINGS.closesSearch());
 int runs=0;
 for(int mask=0;mask<32;mask++)for(int pos=-1;pos<4;pos++)for(int seed=0;seed<100;seed++){
 var list=new ArrayList<Object>(Arrays.asList("Home","Series","Shorts"));
 if(pos>=0)list.add(pos,"FElibrary");
 var original=new ArrayList<>(list);
 SHOW_WATCH_LATER_BUTTON=(mask&1)!=0;SHOW_DOWNLOADS_BUTTON=(mask&2)!=0;SHOW_HISTORY_BUTTON=(mask&4)!=0;SHOW_SEARCH_BUTTON=(mask&8)!=0;SHOW_SETTINGS_BUTTON=(mask&16)!=0;
 List<Object> want=new ArrayList<>(list);
 int idx=pos<0?list.size():pos;
 for(int i=0;i<5;i++) if((mask&(1<<i))!=0)want.add(idx++,Arrays.asList("watch","downloads","history","search","settings").get(i));
 var order=new ArrayList<String>(Arrays.asList("Home","Series","Shorts","FElibrary","watch","history","downloads","search","settings","absent"));
 Collections.shuffle(order,new Random(seed));
 NAVIGATION_BUTTONS_ORDER=order.subList(0,seed%11);
 var queue=new LinkedList<String>();for(String k:NAVIGATION_BUTTONS_ORDER)if(want.contains(k))queue.add(k);
 found.clear();var out=getPivotBarRendererList(list);
 check(found.equals(want));check(list.equals(original));
 for(int i=0;i<want.size();i++)if(NAVIGATION_BUTTONS_ORDER.contains(want.get(i)))want.set(i,queue.remove());
 check(want.equals(out)&&want.equals(navigationButtons));runs++;
 }
 System.out.println(runs+" order/discovery cases passed plus empty/null, icon uniqueness and closesSearch checks");
}}


class LayoutChecks {
static final int ID_CLOSE_BUTTON=42;
static final String SEARCH_BUTTON_TAG="search";
static int opens;
static class ResourceUtils {static Drawable getDrawable(String name){return new ColorDrawable(Color.GRAY);}}
static class ThemeUtils {static int getAppForegroundColor(){return Color.WHITE;}}
static String str(String k){return "Search comments";}
static void showSearchDialog(Context context,View button){opens++;}
static boolean isSearching(){return searchTerms!=null&&!searchTerms.isEmpty()&&isSearchForCurrentVideo();}
private static final String[] COMMENTS_PANEL_ID_PREFIXES = {
            "comment-item-section",
            "engagement-panel-comments-section",
            "post-comments-",
            "shorts-comments-panel"
    };

    
private static void updateSearchButton(View panel) {
        View closeButton = panel.findViewById(ID_CLOSE_BUTTON);
        if (closeButton == null || !(closeButton.getParent() instanceof ViewGroup header)) {
            Logger.printDebug(() -> "Panel close button not found");
            return;
        }

        View searchButton = header.findViewWithTag(SEARCH_BUTTON_TAG);
        if (searchButton == null) {
            searchButton = createSearchButton(header, closeButton);
            if (searchButton == null) {
                return;
            }
        }

        String panelId = EngagementPanel.getLastOpenedPanelId();
        final boolean isCommentsPanel = Utils.startsWithAny(panelId, COMMENTS_PANEL_ID_PREFIXES)
                || isThreadPanel(panelId);
        searchButton.setVisibility(isCommentsPanel ? View.VISIBLE : View.GONE);
        if (isCommentsPanel) {
            updateSearchButtonIcon(searchButton);
        }
    }

    
    private static View createSearchButton(ViewGroup header, View closeButton) {
        Context context = header.getContext();
        Drawable icon = ResourceUtils.getDrawable("morphe_comment_search_button");
        if (icon == null) {
            Logger.printException(() -> "Comment search drawable not found");
            return null;
        }

        ViewGroup.LayoutParams params;
        if (header instanceof LinearLayout) {
            LinearLayout.LayoutParams linearParams = new LinearLayout.LayoutParams(Dim.dp48, Dim.dp48);
            linearParams.gravity = Gravity.CENTER_VERTICAL;
            params = linearParams;
        } else if (header instanceof RelativeLayout && closeButton.getId() != View.NO_ID) {
            RelativeLayout.LayoutParams relativeParams = new RelativeLayout.LayoutParams(Dim.dp48, Dim.dp48);
            relativeParams.addRule(RelativeLayout.START_OF, closeButton.getId());
            relativeParams.addRule(RelativeLayout.CENTER_VERTICAL);
            params = relativeParams;
        } else {
            Logger.printDebug(() -> "Unsupported panel header layout: " + header.getClass().getName());
            return null;
        }

        FrameLayout button = new FrameLayout(context);
        button.setTag(SEARCH_BUTTON_TAG);
        button.setContentDescription(str("morphe_comment_search_title"));
        button.setClickable(true);
        button.setFocusable(true);

        ImageView iconView = new ImageView(context);
        iconView.setImageDrawable(icon.mutate());
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.addView(iconView, new FrameLayout.LayoutParams(Dim.dp24, Dim.dp24, Gravity.CENTER));
        button.setOnClickListener(view -> showSearchDialog(view.getContext(), view));

        header.addView(button, Math.max(header.indexOfChild(closeButton), 0), params);
        return button;
    }

    /**
     * The icon is filled while searching, so it's clear why comments are missing.
     */
    private static void updateSearchButtonIcon(View searchButton) {
        if (searchButton instanceof ViewGroup group && group.getChildAt(0) instanceof ImageView iconView) {
            Drawable icon = iconView.getDrawable();
            if (icon != null) {
                icon.setTint(ThemeUtils.getAppForegroundColor());
                iconView.setImageLevel(isSearching() ? 1 : 0);
            }
        }
    }

    
static void headers(Context a){
 for(int mode=0;mode<4;mode++){
 ViewGroup h=mode%2==0?new LinearLayout(a):new RelativeLayout(a);
 h.setLayoutDirection(mode<2?0:1);
 View close=new View(a);close.setId(ID_CLOSE_BUTTON);
 if(h instanceof RelativeLayout){
 RelativeLayout.LayoutParams lp=new RelativeLayout.LayoutParams(48,48);
 lp.addRule(RelativeLayout.ALIGN_PARENT_END);
 h.addView(close,lp);
 }else h.addView(close,48,48);
 View prev=null;
 for(String panel:new String[]{"comment-item-section","shorts-comments-panel","post-comments-42","engagement-panel-comments-section","comment-replies-item-section","engagement-panel-comment-replies","highlighted-comment","comment-highlight","engagement-panel-comments-highlight","engagement-panel-highlighted-comment","video-description-ep-identifier","playlist","highlighted-comment"}){
 EngagementPanel.p=panel;updateSearchButton(h);updateSearchButton(h);
 View b=h.findViewWithTag(SEARCH_BUTTON_TAG);
 Probe.check(b!=null&&h.getChildCount()==2&&(prev==null||prev==b));prev=b;
 boolean visible=!panel.equals("playlist")&&!panel.startsWith("video-description");
 Probe.check((b.getVisibility()==View.VISIBLE)==visible);
 if(visible){
 h.measure(1073741824+320,1073741824+48);h.layout(0,0,320,48);
 Probe.check(b.getWidth()==48&&b.getHeight()==48);
 Probe.check(b.getRight()<=close.getLeft()||close.getRight()<=b.getLeft());
 int before=opens;Probe.check(b.performClick()&&opens==before+1);
 Probe.check(b.isFocusable()&&b.getContentDescription().length()>0);
 }}
 }
 FrameLayout unsupported=new FrameLayout(a);updateSearchButton(unsupported);
 View x=new View(a);x.setId(ID_CLOSE_BUTTON);unsupported.addView(x);
 updateSearchButton(unsupported);Probe.check(unsupported.getChildCount()==1);
 System.out.println("PASS recycled headers, visibility, click routing, LTR/RTL, missing and unsupported headers");
}
static int plays,closes;
static Object modernActionButtonRef;
static void clickModernButton(Object v,String action){if(action.equals("play/pause"))plays++;}
static void closeBar(){closes++;}
private static boolean setText(TextView view, String text) {
        if (view == null) return false;

        if (!text.contentEquals(view.getText())) {
            view.setText(text);
        }

        return true;
    }

    
static void footer(LinearLayout controlsLayout){
 Context a=controlsLayout.getContext();
 LinearLayout labels=new LinearLayout(a);labels.setOrientation(LinearLayout.VERTICAL);
 TextView title=new TextView(a),channel=new TextView(a);
 for(TextView t:new TextView[]{title,channel}){
 t.setTextSize(0,14);t.setSingleLine(true);
 t.setEllipsize(android.text.TextUtils.TruncateAt.END);labels.addView(t,-1,22);
 }
 controlsLayout.addView(labels,new LinearLayout.LayoutParams(0,44,1));
 ImageView playPause=new ImageView(a),close=new ImageView(a);
 controlsLayout.addView(playPause,48,48);controlsLayout.addView(close,48,48);
                 playPause.setOnClickListener(v ->
                        clickModernButton(modernActionButtonRef, "play/pause"));
                 close.setOnClickListener(v -> closeBar());
 for(int dir:new int[]{0,1}) for(int width:new int[]{192,280,300,540})for(int height:new int[]{160,280,120,320}){
 controlsLayout.setLayoutDirection(dir);
 setText(title,"A long video title for width "+width);
 setText(channel,"Channel "+height);
 for(int pass=0;pass<3;pass++){
 controlsLayout.forceLayout();
 controlsLayout.measure(1073741824+width,1073741824+height);
 controlsLayout.layout(0,0,width,height);
 }
 Probe.check(title.getText().toString().endsWith(""+width)&&channel.getText().toString().endsWith(""+height));
 System.out.println("layout "+width+"x"+height+" top="+labels.getTop()+" bottom="+labels.getBottom()+" width="+labels.getWidth()+" padding="+controlsLayout.getPaddingTop());
 Probe.check(labels.getTop()>=height-56&&labels.getWidth()>0&&labels.getBottom()<=height);
 Probe.check(playPause.getRight()<=close.getLeft()||close.getRight()<=playPause.getLeft());
 for(View child:new View[]{playPause,close}){
 Probe.check(child.getWidth()==48&&child.getHeight()==48&&child.getTop()>=height-56&&child.getBottom()<=height);
 int before=child==playPause?plays:closes;
 int[] received={0};
 child.setOnTouchListener((v,event)->{received[0]|=1<<event.getActionMasked();return true;});
 for(int action:new int[]{0,1}){
 long now=android.os.SystemClock.uptimeMillis();
 MotionEvent e=MotionEvent.obtain(now,now,action,child.getLeft()+24,child.getTop()+24,0);
 controlsLayout.dispatchTouchEvent(e);e.recycle();
 }
 Probe.check(received[0]==3);
 Probe.check(child.performClick());
 Probe.check((child==playPause?plays:closes)==before+1);
 }
 Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
 controlsLayout.draw(new Canvas(bitmap));
 Probe.check(bitmap.getPixel(1,1)==0&&bitmap.getPixel(1,height-1)==Color.BLACK);
 bitmap.recycle();
 }
 System.out.println("PASS 32 resized footer view cases with metadata, inset pixels and touch targets");
}


 static class Dim {static int dp48=48,dp24=24; static int dp(int n){return n;} }
 static int setting;
 static class Settings {static class MINIPLAYER_FOOTER_WIDTH {static int get(){return setting;}}}
 static Rect barSpan=new Rect(), barBounds=new Rect(),currentBounds=barBounds,videoRect=new Rect();
 static int BAR_HEIGHT=56,BAR_MARGIN=8,resizedWidth,videoFormatWidth,videoFormatHeight;
 static boolean FOOTER=true;
 static boolean morphing,minimized;
 static boolean isPlayerMinimized(){return minimized;}
 static void reapplyBarBounds(){barBounds.set(8,744,1492,800);layout(800);}
 static void pinch(View controlsLayout,boolean expand){
 final ScaleGestureDetector scale = FOOTER ? new ScaleGestureDetector(controlsLayout.getContext(),
                    new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        @Override
                        public boolean onScale(ScaleGestureDetector detector) {
                            if (!morphing && isPlayerMinimized()) {
                                resizedWidth = Math.round(currentBounds.width() * detector.getScaleFactor());
                                reapplyBarBounds();
                            }
                            return true;
                        }
                    }) : null;

 long start=android.os.SystemClock.uptimeMillis();
 MotionEvent.PointerProperties[] pp=new MotionEvent.PointerProperties[2];
 MotionEvent.PointerCoords[] pc=new MotionEvent.PointerCoords[2];
 for(int i=0;i<2;i++){
 pp[i]=new MotionEvent.PointerProperties();pp[i].id=i;pp[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
 pc[i]=new MotionEvent.PointerCoords();pc[i].pressure=1;pc[i].size=1;pc[i].y=320;
 }
 for(int i=0;i<10;i++){
 int span=expand?160+Math.min(6,Math.max(0,i-1))*80:720-Math.min(6,Math.max(0,i-1))*70;
 pc[0].x=480-span/2;pc[1].x=480+span/2;
 int action=i==0?0:i==1?261:i==8?262:i==9?1:2;
 MotionEvent e=MotionEvent.obtain(start,start+20*i,action,i==0||i==9?1:2,pp,pc,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
 scale.onTouchEvent(e);e.recycle();
 }
 }
 static void gestures(View controlsLayout){
 setting=300;resizedWidth=0;reapplyBarBounds();
 Probe.check(barBounds.width()==300);
 minimized=false;pinch(controlsLayout,true);Probe.check(resizedWidth==0);
 minimized=true;morphing=true;pinch(controlsLayout,true);Probe.check(resizedWidth==0);
 morphing=false;pinch(controlsLayout,true);int wide=barBounds.width();
 Probe.check(wide>300);pinch(controlsLayout,false);
 Probe.check(barBounds.width()<wide && barBounds.width()>=192);
 resizedWidth=0;reapplyBarBounds();Probe.check(barBounds.width()==300);
 System.out.println("Pinch, transition guard and reset passed");
 }
 static void layout(int bottom){
             final int available = bottom - barSpan.top - BAR_MARGIN - BAR_HEIGHT;
            final int requested = resizedWidth > 0 ? resizedWidth
                    : Dim.dp(Math.min(4096, Math.max(0, Settings.MINIPLAYER_FOOTER_WIDTH.get())));
            final int width = Math.min(barBounds.width(), Math.max(Dim.dp(192), requested));
            final int videoHeight = Math.max(0, Math.min(available, Math.round(width * 9f / 16)));
            barBounds.left += (barBounds.width() - width) / 2;
            barBounds.right = barBounds.left + width;
            barBounds.top -= videoHeight;

 }
 static void video(){
             if (FOOTER && currentBounds.height() > BAR_HEIGHT && currentBounds.width() > 0) {
                // Fit the whole video above the controls, including portrait and square uploads.
                final float ratio = videoFormatWidth > 0 && videoFormatHeight > 0
                        ? (float) videoFormatWidth / videoFormatHeight : 16f / 9;
                final int height = currentBounds.height() - BAR_HEIGHT;
                final int w = Math.min(currentBounds.width(), Math.max(1, Math.round(height * ratio)));
                final int h = Math.min(height, Math.max(1, Math.round(w / ratio)));
                final int x = currentBounds.left + (currentBounds.width() - w) / 2;
                final int y = currentBounds.top + (height - h) / 2;
                videoRect.set(x, y, x + w, y + h);
                return;
            }


 }
 static List<String> searchTerms;
static final String COMMENT_THREAD_PATH="comment_thread.e", COMMENT_PATH="comment.e";
static final Object commentReplies=new Object();
static final Map<Integer,SearchedComment> searchedComments=new HashMap<>();
static final ThreadLocal<CommentDecision> lastComment=new ThreadLocal<>();
static boolean repliesOutsideComments;
static void rememberIds(SearchedComment a,CommentDecision b){throw new AssertionError();}
static boolean isRepliesHidden(CharSequence p,byte[] b,List<String> t,CommentDecision c){throw new AssertionError();}
static class LithoFilterPatch {static int removed;static void removeFilteredElementListItem(Object o){removed++;}}
static class Logger {static void printException(java.util.function.Supplier<String> s){throw new AssertionError();}static void printDebug(java.util.function.Supplier<String> s){}}
private static final class SearchedComment {
        final byte[] buffer;
        final List<String> terms;
        final boolean hidden;
        /**
         * Found when they are first needed, see {@link #repliesOutsideComments}.
         */
        
        volatile List<String> ids;
        /**
         * Decision of the last layout of the comment.
         */
        volatile CommentDecision decision;

        SearchedComment(byte[] buffer, List<String> terms, boolean hidden) {
            this.buffer = buffer;
            this.terms = terms;
            this.hidden = hidden;
        }
    }
private static final class CommentDecision {
        final List<String> terms;
        final boolean hidden;
        /**
         * If the replies of the hidden comment, which are laid out after it, are not yet hidden.
         */
        boolean hideReplies;

        CommentDecision(List<String> terms, boolean hidden) {
            this.terms = terms;
            this.hidden = hidden;
            this.hideReplies = hidden;
        }
    }
static boolean row(String identifier,String path,String message,Object matchedGroup) {
 Object contextInterface=null;
 byte[] buffer=message.getBytes(StandardCharsets.UTF_8);
        List<String> terms = searchTerms;
        if (terms.isEmpty() || !isSearchForCurrentVideo()) {
            return false;
        }

        // Replies can be standalone comments. Never filter an inner comment a second time,
        // or mistake its controls for a separate replies button.
        if (!Utils.contains(path, COMMENT_THREAD_PATH) && Utils.contains(path, COMMENT_PATH)) {
            if (searchThreadPanelId == null || matchedGroup == commentReplies
                    || !COMMENT_PATH.equals(identifier)) {
                return false;
            }
        }

        CommentDecision last = lastComment.get();

        if (matchedGroup == commentReplies) {
            if (Utils.contains(path, COMMENT_THREAD_PATH)) {
                return false; // Part of a comment.
            }
            if (!repliesOutsideComments) {
                repliesOutsideComments = true;
                synchronized (searchedComments) {
                    for (SearchedComment searched : searchedComments.values()) {
                        CommentDecision decision = searched.decision;
                        if (decision != null) {
                            rememberIds(searched, decision);
                        }
                    }
                }
            }
            return isRepliesHidden(path, buffer, terms, last);
        }

        // Only the outermost component of the comment, the component right inside the thread such as
        // 'comment_thread.e|ContainerType|', holds the whole comment, such as its author and its text,
        // and it shows or hides the comment as a whole. The inner components are never hidden: Litho also
        // lays them out apart from their comment, such as the like button when its count changes or the
        // button that shows the replies, and their buffer holds only their own part of the comment.
        // As all comments are laid out from the same components, their paths do not tell which comment
        // an inner component is of, but the inner components of a hidden comment are never shown anyway.
        String commentPath = path.toString();
        final int identifierStart = commentPath.lastIndexOf('|', commentPath.length() - 2)
                - identifier.length();
        if (identifierStart < 0 || !commentPath.startsWith(identifier, identifierStart)
                || (identifierStart > 0 && commentPath.charAt(identifierStart - 1) != '|')) {
            return false;
        }

        if (buffer.length == 0) {
            return false; // Nothing to search.
        }

        final int contentHash = Arrays.hashCode(buffer);
        SearchedComment searched = searchedComments.get(contentHash);
        if (searched == null || searched.terms != terms || !Arrays.equals(searched.buffer, buffer)) {
            // The buffer is not text, but the text of the comment is in it as UTF-8.
            String text = foldCase(new String(buffer, StandardCharsets.UTF_8));
            searched = new SearchedComment(buffer, terms, !containsAllTerms(text, terms));
            searchedComments.put(contentHash, searched);
        }
        final boolean hidden = searched.hidden;
        CommentDecision decision = new CommentDecision(terms, hidden);
        lastComment.set(decision);
        searched.decision = decision;
        if (repliesOutsideComments) {
            rememberIds(searched, decision);
        }
        if (hidden) {
            // The comment is not the root of its element, so its list item would stay in the list with
            // no height, and scrolling would lay out and bind many empty items for each comment shown.
            // The list is loaded again when the search changes, which brings the removed comments back.
            LithoFilterPatch.removeFilteredElementListItem(contextInterface);
        }
        Logger.printDebug(() -> (hidden ? "Hiding comment: " : "Showing comment: ") + commentPath);
        return hidden;
    }


static void rows(){
 String root="panel|comment.e|ContainerType|";
 for(String id:THREAD_PANEL_ID_PREFIXES){
  EngagementPanel.p=id+"-1";searchThreadPanelId=EngagementPanel.p;
  searchTerms=parseSearch("needle"); int count=LithoFilterPatch.removed;
  Probe.check(row("comment.e",root,"unrelated",null));
  Probe.check(!row("comment.e",root,"Needle",null));
  Probe.check(!row("comment.e",root,"",null));
  Probe.check(!row("comment.e",root+"child|ContainerType|","unrelated",null));
  Probe.check(!row("comment.e",root,"unrelated",commentReplies));
  Probe.check(!row("child",root+"child|ContainerType|","unrelated",null));
  Probe.check(!row("comment.e","panel|xcomment.e|ContainerType|","unrelated",null));
  searchTerms=parseSearch("unrelated");Probe.check(!row("comment.e",root,"unrelated",null));
  Probe.check(row("comment.e",root,"Needle",null));
  EngagementPanel.p=id+"-2";Probe.check(!row("comment.e",root,"Needle",null));
  EngagementPanel.p="comment-item-section";Probe.check(!row("comment.e",root,"Needle",null));
  searchThreadPanelId=null;
  Probe.check(!row("comment.e",root,"Needle",null));
  Probe.check(row("comment_thread.e","panel|comment_thread.e|ContainerType|","Needle",null));
  searchTerms=Collections.emptyList();
  Probe.check(!row("comment_thread.e","panel|comment_thread.e|ContainerType|","Needle",null));
  Probe.check(LithoFilterPatch.removed==count+3);
 }
 System.out.println("84 row filtering checks passed");
}
static class Utils {static boolean contains(CharSequence text,String term){return text.toString().contains(term);}static boolean startsWithAny(String text,String[] a){return text!=null&&Arrays.stream(a).anyMatch(text::startsWith);}}
 static String searchThreadPanelId,searchVideoId="a";
 static class EngagementPanel {static String p;static String getLastOpenedPanelId(){return p;}}
 static class VideoInformation {static String v="a";static String getVideoId(){return v;}}
     private static final String[] THREAD_PANEL_ID_PREFIXES = {
            "comment-replies-item-section",
            "engagement-panel-comment-replies",
            "highlighted-comment",
            "comment-highlight",
            "engagement-panel-comments-highlight",
            "engagement-panel-highlighted-comment"
    };

    private static boolean isThreadPanel(String id) {
        return id != null && Utils.startsWithAny(id, THREAD_PANEL_ID_PREFIXES);
    }


     private static boolean isSearchForCurrentVideo() {
        if (!searchVideoId.equals(VideoInformation.getVideoId())) return false;

        String panelId = EngagementPanel.getLastOpenedPanelId();
        String threadId = searchThreadPanelId;
        return threadId == null ? !isThreadPanel(panelId) : threadId.equals(panelId);
    }


private static final Pattern SEARCH_TERM_PATTERN = Pattern.compile("\"([^\"]*)\"|(\\S+)");
    private static boolean containsAllTerms(String text, List<String> terms) {
        for (String term : terms) {
            if (!text.contains(term)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Ignores the case, and the dotted and dotless i of Turkish, whatever the language of the device.
     * Otherwise, with a Turkish device "IPHONE" is not found when searching "iphone".
     */
    private static String foldCase(String text) {
        return text.toLowerCase(Locale.ROOT)
                .replace("̇", "") // Combining dot above, left by lowercasing the dotted capital I.
                .replace('ı', 'i'); // Dotless small i.
    }

    /**
     * @return Words and quoted phrases of the search, all of which a comment must contain.
     */
    private static List<String> parseSearch(String text) {
        List<String> terms = new ArrayList<>();
        Matcher matcher = SEARCH_TERM_PATTERN.matcher(foldCase(text));
        while (matcher.find()) {
            String phrase = matcher.group(1);
            String term = phrase != null
                    ? phrase.trim().replaceAll("\\s+", " ")
                    // An unclosed quote is ignored.
                    : Objects.requireNonNull(matcher.group(2)).replace("\"", "");
            if (!term.isEmpty()) {
                terms.add(term);
            }
        }
        return terms;
    }

 public static void main(String[] args){
 rows();Probe.check(containsAllTerms(foldCase("MY title İstanbul"),parseSearch("\"my title\" istanbul")));
 Probe.check(!containsAllTerms("hello",parseSearch("hello world")));
 int checks=0;
 for(int w:new int[]{160,320,414,768,1200}) for(int h:new int[]{80,120,240,400,800})
 for(int d:new int[]{-1,0,191,192,280,1024,Integer.MAX_VALUE}) for(int pinch:new int[]{0,180,360,900})
 for(int ratio:new int[]{0,9,16,32}){
 setting=d;resizedWidth=pinch;videoFormatWidth=ratio;videoFormatHeight=16;
 barBounds.set(8,h-56,w-8,h);layout(h);video();
 Probe.check(barBounds.left>=8&&barBounds.right<=w-8&&barBounds.top>=8);
 Probe.check(videoRect.top>=barBounds.top&&videoRect.bottom<=h-56&&videoRect.left>=barBounds.left&&videoRect.right<=barBounds.right);
 Probe.check(videoRect.width()>0&&videoRect.height()>0); checks++;
 }
 System.out.println(checks+" layout cases passed");
 for(String id:THREAD_PANEL_ID_PREFIXES){
 EngagementPanel.p=id+"-42";searchThreadPanelId=null;Probe.check(!isSearchForCurrentVideo());
 searchThreadPanelId=EngagementPanel.p;Probe.check(isSearchForCurrentVideo());
 EngagementPanel.p=id+"-43";Probe.check(!isSearchForCurrentVideo());
 EngagementPanel.p="comment-item-section";Probe.check(!isSearchForCurrentVideo());
 searchThreadPanelId=null;Probe.check(isSearchForCurrentVideo());
 VideoInformation.v="b";Probe.check(!isSearchForCurrentVideo());VideoInformation.v="a";
 }
 Probe.check(!isThreadPanel(null)&&!isThreadPanel("video-description-ep-identifier"));
 System.out.println("Thread scope checks passed");
 }
}
