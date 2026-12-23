/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/4963
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.extension.youtube.patches;

import static app.morphe.extension.shared.StringRef.str;

import androidx.annotation.Nullable;

import com.google.protobuf.ByteString;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.BooleanState;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.CapabilitiesMapping;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.CapabilitiesSubscriptionConfig;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.Command;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.CommandList;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.ComponentType;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.DialogContent;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.DialogTheme;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.Element;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.ElementModel;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.ElementType;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.EnvironmentFields;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.EnvironmentSubscriptionConfig;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.IntState;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.LightboxCloseButton;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.LightboxContent;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.LightboxModel;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.LockupModel;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.SetStateCommand;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.ShowDialogCommand;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.StateMapping;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.StateSubscriptionConfig;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.SubscriptionConfig;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.TemplateConfig;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.ThemeMapping;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.ThemeSubscriptionConfig;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.UriTemplateConfig;
import app.morphe.extension.youtube.innertube.PostImageLightboxOuterClass.VectorState;
import app.morphe.extension.youtube.patches.utils.ElementTemplate;
import app.morphe.extension.youtube.patches.utils.FeedVideoCardsPatch;
import app.morphe.extension.youtube.patches.utils.ProtoNode;
import app.morphe.extension.youtube.settings.Settings;

@SuppressWarnings({"unused", "SpellCheckingInspection"})
public final class OpenPostImagesFullscreenPatch {

    /**
     * Images can open the posts feed or the community of the channel a member posted in.
     */
    private static final String POSTS_FEED_BROWSE_ID = "FEpost_home";
    private static final String COMMUNITY_PAGE_BROWSE_ID = "FEcommunity_page";

    /**
     * Field numbers of the command an image of a post runs when tapped:
     * of each image of a post with many images, and of the image of a post with one image.
     * Other parts of the post, such as the 'View all posts' button, have other field numbers.
     */
    private static final int[][] IMAGE_TAP_COMMAND_PATHS = {
            {9, 1, 30},
            {2, 30}
    };
    private static final int INNERTUBE_COMMAND_FIELD = 169495254;
    private static final int BROWSE_ENDPOINT_FIELD = 48687626;
    private static final int BROWSE_ID_FIELD = 2;

    /**
     * Image of the posts of the card layout (lockup.e), of a post with one image and of each
     * image of a post with many images. The templates of the card layout cannot open the image
     * in fullscreen, so its command is replaced with the command the posts feed runs
     * to open the image in fullscreen.
     */
    private static final int CARD_IMAGE_FIELD = 2120;
    private static final int IMAGE_COMMAND_FIELD = 30;
    /**
     * The images of a post with many images, each in an item with its image.
     */
    private static final int MULTI_IMAGE_FIELD = 2911;
    private static final int MULTI_IMAGE_ITEM_FIELD = 1;
    /**
     * Key of the state of the image indicator of a post with many images, which the fullscreen
     * view of the images uses with {@link #FULLSCREEN_INDEX_STATE_SUFFIX} for its shown image.
     */
    private static final int MULTI_IMAGE_STATE_KEY_FIELD = 2;
    private static final String FULLSCREEN_INDEX_STATE_SUFFIX = "_lb";

    private static final java.util.concurrent.atomic.AtomicBoolean probeOnce = new java.util.concurrent.atomic.AtomicBoolean();
    private static final ThreadLocal<Boolean> testing = ThreadLocal.withInitial(() -> false);
    private static byte[] wrap(byte[] data, int... path) throws IOException {
        for (int i = path.length - 1; i >= 0; i--) data = ProtoNode.encodeMessage(path[i], data);
        return data;
    }
    private static void probe() throws IOException {
        testing.set(true);
        try {
            boolean enabled = Settings.OPEN_POST_IMAGES_FULLSCREEN.get();
            byte[] target = wrap(ProtoNode.encodeString(2,"FEcommunity_page"),30,169495254,48687626);
            byte[] headerCommand = wrap(ProtoNode.concat(wrap(ProtoNode.encodeString(2,"FEcommunity_page"),169495254,48687626),
                    wrap(ProtoNode.encodeString(1,"https://yt3.ggpht.com/metadata"),7)),30);
            byte[] title = wrap(ProtoNode.concat(ProtoNode.encodeString(1,"Channel community"), headerCommand),2);
            byte[][] photos = {ProtoNode.encodeString(1,"https://yt3.ggpht.com/first.jpg"),
                               ProtoNode.encodeString(1,"https://lh3.googleusercontent.com/second.jpg")};
            byte[] subscriptions = ProtoNode.concat(wrap(ProtoNode.encodeString(1,"theme"),386334485,1),
                        wrap(ProtoNode.encodeString(1,"cap"),386334486,1));
            for (int field : new int[]{2,2120}) {
                byte[][] comments = new byte[2][];
                byte[][] rows = new byte[2][];
                for (int i=0;i<2;i++) {
                    comments[i] = wrap(ProtoNode.encodeString(2,"comments-"+i),7,30,169495254,48687626);
                    rows[i] = wrap(ProtoNode.concat(wrap(ProtoNode.concat(photos[i],target),field),comments[i]),1);
                }
                byte[] contextData = ProtoNode.concat(ProtoNode.encodeString(3,"context"),ProtoNode.encodeString(5,"environment"));
                byte[] data = ProtoNode.concat(title,wrap(ProtoNode.concat(rows),36905));
                if (field==2120) data = wrap(ProtoNode.concat(wrap(ProtoNode.concat(contextData,data),5,413471385),wrap(subscriptions,6)),1,168777401);
                byte[] actual = onElementLoaded(data);
                boolean valid = true;
                if (!enabled) valid = actual == data;
                else {
                    List<ProtoNode> commands = ProtoNode.findMessages(ProtoNode.parse(actual),2120,30);
                    valid = commands.size()==(field==2120 ? 2 : 0);
                    for (int i=0;i<2;i++) {
                        byte[] imageData = photos[i];
                        if (field==2120) {
                            byte[] payload = commands.get(i).getPayload();
                            Command action = Command.parseFrom(payload).getCommandList().getCommands(0);
                            ShowDialogCommand dialog = action.getCommandSequence().getCommands(1).getShowDialog();
                            LightboxContent content = dialog.getContent().getElement().getType().getComponentType().getModel().getLightbox().getContent();
                            valid &= dialog.getFullscreen() && dialog.getCancelable() && content.getImageCount()==1
                                    && content.getImage(0).equals(ByteString.copyFrom(photos[i]));
                            imageData = ProtoNode.concat(imageData,wrap(payload,30));
                        }
                        rows[i] = wrap(ProtoNode.concat(wrap(imageData,field),comments[i]),1);
                    }
                    byte[] expected = ProtoNode.concat(title,wrap(ProtoNode.concat(rows),36905));
                    if (field==2120) expected = wrap(ProtoNode.concat(wrap(ProtoNode.concat(contextData,expected),5,413471385),wrap(subscriptions,6)),1,168777401);
                    valid &= Arrays.equals(actual, expected);
                }
                android.util.Log.i("PostCheck",(valid?"PASS ":"FAIL ")+"two members field="+field+" enabled="+enabled);
            }
            if (!enabled) return;
            for (String id : new String[]{"FEpost_home","FEcommunity_page","FEcommunity_page_extra","FEother"}) {
                byte[] cmd = wrap(ProtoNode.encodeString(2,id),30,169495254,48687626);
                byte[] photo = ProtoNode.encodeString(1,"https://yt3.ggpht.com/test.jpg");
                byte[] header = wrap(cmd,7);
                for (int[] path : IMAGE_TAP_COMMAND_PATHS) {
                    int[] parent = Arrays.copyOf(path,path.length-1);
                    byte[] original = ProtoNode.concat(header,wrap(ProtoNode.concat(photo,cmd),parent));
                    byte[] expected = id.equals("FEpost_home") || id.equals("FEcommunity_page")
                            ? ProtoNode.concat(header,wrap(photo,parent)) : original;
                    byte[] result = onElementLoaded(original);
                    android.util.Log.i("PostCheck", (Arrays.equals(result,expected) ? "PASS " : "FAIL ") + id + Arrays.toString(path));
                }
                byte[] image = wrap(ProtoNode.concat(photo,cmd),2120);
                byte[] multi = wrap(ProtoNode.concat(wrap(image,1),wrap(image,1),ProtoNode.encodeString(2,"index")),2911);
                byte[] subs = ProtoNode.concat(wrap(ProtoNode.encodeString(1,"theme"),386334485,1),
                        wrap(ProtoNode.encodeString(1,"cap"),386334486,1));
                for (boolean carousel : new boolean[]{false,true}) {
                    byte[] model = ProtoNode.concat(ProtoNode.encodeString(3,"context"),ProtoNode.encodeString(5,"environment"),
                            carousel ? multi : image, header);
                    byte[] input = wrap(ProtoNode.concat(wrap(model,5,413471385),wrap(subs,6)),1,168777401);
                    byte[] output = onElementLoaded(input);
                    boolean ok = true;
                    if (id.equals("FEcommunity_page") || id.equals("FEpost_home")) {
                        List<ProtoNode> tree = ProtoNode.parse(output);
                        List<ProtoNode> buttons = ProtoNode.findMessages(tree,2120,30);
                        ok = buttons.size() == (carousel ? 2 : 1) && ProtoNode.findMessages(tree,7,30).size()==1;
                        for (int i=0;i<buttons.size();i++) {
                            Command action = Command.parseFrom(buttons.get(i).getPayload()).getCommandList().getCommands(0);
                            if (carousel) {
                                SetStateCommand s = action.getCommandSequence().getCommands(0).getSetState();
                                ok &= "index_lb".equals(s.getKey()) && IntState.parseFrom(s.getValue()).getValue()==i;
                                action = action.getCommandSequence().getCommands(1);
                            }
                            ShowDialogCommand d = action.getCommandSequence().getCommands(1).getShowDialog();
                            LightboxContent c = d.getContent().getElement().getType().getComponentType().getModel().getLightbox().getContent();
                            ok &= d.getFullscreen() && d.getCancelable() && c.getImageCount()==buttons.size()
                                    && c.getImage(i).equals(ByteString.copyFrom(photo));
                        }
                    } else ok = Arrays.equals(input, output);
                    android.util.Log.i("PostCheck",(ok?"PASS ":"FAIL ") + id + " card carousel=" + carousel);
                }
            }
        } finally { testing.remove(); }
    }

    private OpenPostImagesFullscreenPatch() {
    }

    /**
     * Injection point.
     * <p>
     * The images of a post open the posts feed when tapped, where the image must be tapped
     * again to open it in fullscreen. Without the command of the image, the post opens
     * the image in fullscreen. The images of the card layout do nothing without their command,
     * so their command opens the image in fullscreen instead.
     */
    @Nullable
    public static byte[] onElementLoaded(@Nullable byte[] bytes) {
        if (probeOnce.compareAndSet(false, true)) {
            try { probe(); } catch (Throwable e) { android.util.Log.e("PostCheck", "FAIL " + e); }
        }
        if (!Settings.OPEN_POST_IMAGES_FULLSCREEN.get() || bytes == null) {
            return bytes;
        }
        String text = FeedVideoCardsPatch.getElementText(bytes);
        if (!text.contains(POSTS_FEED_BROWSE_ID) && !text.contains(COMMUNITY_PAGE_BROWSE_ID)) {
            return bytes;
        }

        try {
            byte[] result = rewriteImageCommands(bytes);
            if (result != bytes) {
                if (!testing.get()) android.util.Log.i("PostCheck","MODIFIED " + text.contains(COMMUNITY_PAGE_BROWSE_ID));
                Logger.printDebug(() -> "Changed the navigation command of post images");
            }
            return result;
        } catch (Exception ex) {
            Logger.printException(() -> "onElementLoaded failure", ex);
            return bytes;
        }
    }

    static byte[] rewriteImageCommands(byte[] bytes) throws IOException {
        List<ProtoNode> root = ProtoNode.parse(bytes);
        if (root == null) {
            return bytes;
        }

            if (!testing.get()) {
                for (ProtoNode ep : ProtoNode.findMessages(root, BROWSE_ENDPOINT_FIELD)) {
                    ProtoNode n = ProtoNode.field(ep.children, 2);
                    if (n == null || !java.util.Set.of("FEcommunity_page", "FEpost_home").contains(String.valueOf(n.decodeText()))) continue;
                    String p = "";
                    for (ProtoNode a = ep; a != null; a = a.getParent()) p = a.getFieldNumber() + "/" + p;
                    android.util.Log.i("PostCheck", "LIVE " + n.decodeText() + " " + p);
                }
            }
        boolean modified = false;
        for (int[] path : IMAGE_TAP_COMMAND_PATHS) {
            for (ProtoNode command : ProtoNode.findMessages(root, path)) {
                if (opensPostDestination(command)) {
                    command.remove();
                    modified = true;
                }
            }
        }
        if (replaceCardImageCommands(bytes, root)) {
            modified = true;
        }
        return modified ? ProtoNode.write(root) : bytes;
    }

    private static boolean opensPostDestination(ProtoNode command) {
        List<ProtoNode> fields = command.children;
        if (fields == null) {
            return false;
        }
        ProtoNode browseId = ProtoNode.field(ProtoNode.message(fields,
                INNERTUBE_COMMAND_FIELD, BROWSE_ENDPOINT_FIELD), BROWSE_ID_FIELD);
        if (browseId == null) {
            return false;
        }
        String id = browseId.decodeText();
        if (POSTS_FEED_BROWSE_ID.equals(id)) {
            return true;
        }
        if (!COMMUNITY_PAGE_BROWSE_ID.equals(id)) {
            return false;
        }

        // The shelf header opens the same community. Require an image source beside the
        // command in this item, not just somewhere in the surrounding shelf.
        ProtoNode image = command.getParent();
        if (image != null && image.children != null) {
            for (String text : ProtoNode.texts(imageFieldsWithoutCommand(image))) {
                if (text.contains(".ggpht.com/") || text.contains(".googleusercontent.com/")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<ProtoNode> imageFieldsWithoutCommand(ProtoNode image) {
        List<ProtoNode> fields = image.children == null ? new ArrayList<>() : new ArrayList<>(image.children);
        fields.removeIf(field -> field.getFieldNumber() == IMAGE_COMMAND_FIELD);
        return fields;
    }

    /**
     * Replaces the command of each image of the card layout with the command that opens
     * the images of the post in fullscreen, with the tapped image shown.
     *
     * @param bytes The element, of which {@code root} is parsed.
     * @return If a command was replaced.
     */
    private static boolean replaceCardImageCommands(byte[] bytes, List<ProtoNode> root) throws IOException {
        List<ProtoNode> images = ProtoNode.findMessages(root, CARD_IMAGE_FIELD);
        if (images.isEmpty()) {
            return false;
        }
        ComponentType card = Element.parseFrom(bytes).getType().getComponentType();
        LockupModel model = card.getModel().getLockupModel();
        SubscriptionConfig subscriptions = card.getSubscriptionConfig();
        ThemeMapping theme = subscriptions.getThemeSubscriptionConfig().getMapping();
        CapabilitiesMapping capabilities = subscriptions.getCapabilitiesSubscriptionConfig().getMapping();
        if (!model.hasContext() || !model.hasEnvironment()
                || !theme.hasIdentifier() || !capabilities.hasIdentifier()) {
            Logger.printDebug(() -> "Post card has no theme or environment");
            return false;
        }
        String uri = testing.get() ? "post_image_lightbox.e:test" : Lightbox.TEMPLATE.getUri();
        if (uri == null) {
            // The images still open the posts feed.
            Logger.printDebug(() -> "Fullscreen post image template is not cached");
            return false;
        }

        Lightbox lightbox = new Lightbox(uri, model, theme.getIdentifier(), capabilities.getIdentifier(),
                testing.get() ? "Close" : str("morphe_settings_close"));

        boolean replaced = false;
        for (Map.Entry<ProtoNode, List<ProtoNode>> post : getPostImages(images).entrySet()) {
            String indexState = null;
            if (post.getKey().getFieldNumber() == MULTI_IMAGE_FIELD) {
                ProtoNode stateKey = ProtoNode.field(post.getKey().children, MULTI_IMAGE_STATE_KEY_FIELD);
                if (stateKey == null) {
                    continue;
                }
                indexState = stateKey.decodeText() + FULLSCREEN_INDEX_STATE_SUFFIX;
            }

            List<ProtoNode> postImages = post.getValue();
            // The fullscreen view shows the images without their command.
            List<ByteString> imageBytes = new ArrayList<>(postImages.size());
            for (ProtoNode image : postImages) {
                imageBytes.add(ByteString.copyFrom(ProtoNode.write(imageFieldsWithoutCommand(image))));
            }
            Command show = lightbox.show(imageBytes, indexState);
            for (int index = 0; index < postImages.size(); index++) {
                ProtoNode command = ProtoNode.field(postImages.get(index).children, IMAGE_COMMAND_FIELD);
                if (command != null && opensPostDestination(command)) {
                    command.setPayload(Lightbox.open(show, index, indexState).toByteArray());
                    replaced = true;
                }
            }
        }
        return replaced;
    }

    /**
     * @return The images of each post, in the order of the post, by the images of a post with many
     *         images or by the image of a post with one image.
     */
    private static Map<ProtoNode, List<ProtoNode>> getPostImages(List<ProtoNode> images) {
        Map<ProtoNode, List<ProtoNode>> posts = new HashMap<>();
        for (ProtoNode image : images) {
            if (image.children == null) {
                continue;
            }
            ProtoNode item = image.getParent();
            ProtoNode multiImage = item == null ? null : item.getParent();
            ProtoNode post = multiImage != null && multiImage.getFieldNumber() == MULTI_IMAGE_FIELD
                    && item.getFieldNumber() == MULTI_IMAGE_ITEM_FIELD
                    ? multiImage
                    : image;
            posts.computeIfAbsent(post, key -> new ArrayList<>()).add(image);
        }
        return posts;
    }

    /**
         * The fullscreen view of the images of a post (post_image_lightbox.e), shown in a dialog
         * the same as the posts feed shows it, with the context of the model of the card.
         */
        private record Lightbox(String uri, LockupModel cardModel, ByteString themeIdentifier,
                                String capabilitiesIdentifier, String closeLabel) {
            /**
             * Fields of the model that the subscriptions write: the capabilities of the app, the index
             * of the shown image, the theme in the context, and the states of the gestures.
             */
            private static final int CAPABILITIES_FIELD = 4;
            private static final int INDEX_STATE_FIELD = 5;
            private static final int TOUCH_POSITION_STATE_FIELD = 8;
            private static final int DRAGGING_STATE_FIELD = 9;
            private static final int WINDOW_INSETS_STATE_FIELD = 11;
            private static final int ORIENTATION_STATE_FIELD = 12;
            private static final int CONTEXT_THEME_FIELD = 352047819;

            private static final int THEME_STATE_ENTITY = 1;
            private static final int THEME_STATE_TYPE = 1;
            private static final int CAPABILITIES_STATE_TYPE = 2;
            private static final int ENVIRONMENT_SUBSCRIPTION_TYPE = 2;
            private static final int CLOSE_BUTTON_TYPE = 1;
            private static final int DIALOG_THEME_COLOR = 0x1A000000;
            private static final String[] DIALOG_THEMES = {"USER_INTERFACE_THEME_LIGHT", "USER_INTERFACE_THEME_DARK"};

            /**
             * States of the gestures, which are reset before the view is shown.
             */
            private static final String DRAG_DISTANCE_STATE = "post_image_lightbox_drag_distance";
            private static final String TOUCH_POSITION_STATE = "post_image_lightbox_touch_position";
            private static final String ZOOMING_STATE = "post_image_lightbox_is_zooming";
            private static final String DRAGGING_STATE = "post_image_lightbox_is_dragging";
            private static final String DRAG_END_STATE = "post_image_lightbox_is_drag_end";
            private static final String WINDOW_INSETS_STATE = "post_image_lightbox_window_insets";
            private static final String ORIENTATION_STATE = "post_image_lightbox_orientation";
            private static final float NO_TOUCH_POSITION = -1;

            /**
             * Uri of the template, with the hash of the version the app has.
             */
            static final ElementTemplate TEMPLATE = new ElementTemplate(
                    "post_image_lightbox.e", null, ElementModel.LIGHTBOX_FIELD_NUMBER,
                    LightboxModel.CONTEXT_FIELD_NUMBER, CAPABILITIES_FIELD);

            private static final Command RESET_GESTURE_STATES = list(
                    setState(DRAG_DISTANCE_STATE, VectorState.newBuilder().setX(0).setY(0).build().toByteString()),
                    setState(TOUCH_POSITION_STATE, VectorState.newBuilder()
                            .setX(NO_TOUCH_POSITION).setY(NO_TOUCH_POSITION).build().toByteString()),
                    setState(ZOOMING_STATE, BooleanState.newBuilder().setValue(false).build().toByteString()),
                    setState(DRAGGING_STATE, BooleanState.newBuilder().setValue(false).build().toByteString()),
                    setState(DRAG_END_STATE, BooleanState.newBuilder().setValue(false).build().toByteString()));

        /**
             * @param indexState Key of the state of the shown image, or null if the post has one image.
             * @return The command that shows the images in fullscreen.
             */
            Command show(List<ByteString> images, @Nullable String indexState) {
                String indexStateKey = indexState == null ? "" : indexState;
                LightboxModel model = LightboxModel.newBuilder()
                        .setContent(LightboxContent.newBuilder()
                                .addAllImage(images)
                                .setIndexStateKey(indexStateKey)
                                .setCloseButton(LightboxCloseButton.newBuilder()
                                        .setLabel(closeLabel)
                                        .setType(CLOSE_BUTTON_TYPE)))
                        .setEnvironment(cardModel.getEnvironment())
                        // The theme subscription adds the theme to the context when the element is shown.
                        .setContext(cardModel.getContext())
                        .build();
                ComponentType lightbox = ComponentType.newBuilder()
                        .setTemplateConfig(TemplateConfig.newBuilder()
                                .setUriTemplateConfig(UriTemplateConfig.newBuilder().setUri(uri)))
                        .setModel(ElementModel.newBuilder().setLightbox(model))
                        .setSubscriptionConfig(subscriptions(indexStateKey))
                        .build();

                ShowDialogCommand.Builder dialog = ShowDialogCommand.newBuilder()
                        .setContent(DialogContent.newBuilder().setElement(Element.newBuilder()
                                .setType(ElementType.newBuilder().setComponentType(lightbox))))
                        .setFullscreen(true)
                        .setCancelable(true)
                        .setAnimation(0)
                        .setStyle(0);
                for (String theme : DIALOG_THEMES) {
                    dialog.addTheme(DialogTheme.newBuilder().setTheme(theme).setColor(DIALOG_THEME_COLOR));
                }
                return sequence(RESET_GESTURE_STATES, Command.newBuilder().setShowDialog(dialog).build());
            }

            /**
             * @param show       Command of {@link #show}.
             * @param indexState Key of the state of the shown image, or null if the post has one image.
             * @return The command that shows the images in fullscreen, with the image at the index shown.
             */
            static Command open(Command show, int index, @Nullable String indexState) {
                if (indexState != null) {
                    show = sequence(setState(indexState, IntState.newBuilder().setValue(index).build().toByteString()), show);
                }
                return list(show);
            }

            /**
             * @return The subscriptions of the theme, the capabilities, the shown image and the gesture
             * states, the same as the posts feed has.
             */
            private SubscriptionConfig subscriptions(String indexStateKey) {
                final int modelField = ElementModel.LIGHTBOX_FIELD_NUMBER;
                final int contextField = LightboxModel.CONTEXT_FIELD_NUMBER;
                return SubscriptionConfig.newBuilder()
                        .setStateSubscriptionConfig(StateSubscriptionConfig.newBuilder()
                                .setModelField(modelField)
                                .addMapping(StateMapping.newBuilder()
                                        .setKey(themeIdentifier)
                                        .addPath(contextField)
                                        .addPath(CONTEXT_THEME_FIELD)
                                        .setEntity(THEME_STATE_ENTITY)
                                        .setType(THEME_STATE_TYPE))
                                .addMapping(stateMapping(capabilitiesIdentifier, CAPABILITIES_FIELD)
                                        .setType(CAPABILITIES_STATE_TYPE))
                                .addMapping(stateMapping(indexStateKey, INDEX_STATE_FIELD))
                                .addMapping(stateMapping(TOUCH_POSITION_STATE, TOUCH_POSITION_STATE_FIELD))
                                .addMapping(stateMapping(DRAGGING_STATE, DRAGGING_STATE_FIELD))
                                .addMapping(stateMapping(WINDOW_INSETS_STATE, WINDOW_INSETS_STATE_FIELD))
                                .addMapping(stateMapping(ORIENTATION_STATE, ORIENTATION_STATE_FIELD)))
                        .setThemeSubscriptionConfig(ThemeSubscriptionConfig.newBuilder()
                                .setModelField(modelField)
                                .setMapping(ThemeMapping.newBuilder()
                                        .setIdentifier(themeIdentifier)
                                        .addPath(contextField)
                                        .addPath(CONTEXT_THEME_FIELD)))
                        .setCapabilitiesSubscriptionConfig(CapabilitiesSubscriptionConfig.newBuilder()
                                .setModelField(modelField)
                                .setMapping(CapabilitiesMapping.newBuilder()
                                        .setIdentifier(capabilitiesIdentifier)
                                        .setResultField(CAPABILITIES_FIELD)))
                        .setEnvironmentSubscriptionConfig(EnvironmentSubscriptionConfig.newBuilder()
                                .setModelField(modelField)
                                .setFields(EnvironmentFields.newBuilder()
                                        .addField(contextField)
                                        .addField(TOUCH_POSITION_STATE_FIELD))
                                .setType(ENVIRONMENT_SUBSCRIPTION_TYPE))
                        .build();
            }

            /**
             * @return Mapping of the state to the field of the model with the same field number.
             */
            private static StateMapping.Builder stateMapping(String key, int field) {
                return StateMapping.newBuilder()
                        .setKey(ByteString.copyFromUtf8(key))
                        .setField(field)
                        .addPath(field);
            }

            /**
             * @param value Serialized state. Not a MessageLite parameter, because the app has its own
             *              MessageLite interface without toByteString().
             */
            private static Command setState(String key, ByteString value) {
                return Command.newBuilder().setSetState(SetStateCommand.newBuilder()
                        .setKey(key)
                        .setValue(value)).build();
            }

            private static Command list(Command... commands) {
                return Command.newBuilder().setCommandList(CommandList.newBuilder()
                        .addAllCommands(Arrays.asList(commands))).build();
            }

            private static Command sequence(Command... commands) {
                return Command.newBuilder().setCommandSequence(CommandList.newBuilder()
                        .addAllCommands(Arrays.asList(commands))).build();
            }
        }
}
