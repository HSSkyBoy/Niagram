package org.telegram.ui.Cells;

import android.net.Uri;

import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.VideoPlayer;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

public final class SharedDocumentThumbHelper {

    @FunctionalInterface
    public interface PhotoSizeSelector {
        TLRPC.PhotoSize select(ArrayList<TLRPC.PhotoSize> sizes, int side);
    }

    public static final class ThumbPlan {
        public final boolean showThumb;
        public final boolean needsQualityThumb;
        public final boolean shouldGenerateQualityThumb;
        public final TLRPC.PhotoSize bigThumb;
        public final TLRPC.PhotoSize smallThumb;
        public final TLObject thumbOwner;
        public final String directImagePath;
        public final boolean useMessageStrippedThumb;

        public ThumbPlan(
                boolean showThumb,
                boolean needsQualityThumb,
                boolean shouldGenerateQualityThumb,
                TLRPC.PhotoSize bigThumb,
                TLRPC.PhotoSize smallThumb,
                TLObject thumbOwner,
                String directImagePath,
                boolean useMessageStrippedThumb
        ) {
            this.showThumb = showThumb;
            this.needsQualityThumb = needsQualityThumb;
            this.shouldGenerateQualityThumb = shouldGenerateQualityThumb;
            this.bigThumb = bigThumb;
            this.smallThumb = smallThumb;
            this.thumbOwner = thumbOwner;
            this.directImagePath = directImagePath;
            this.useMessageStrippedThumb = useMessageStrippedThumb;
        }
    }

    private SharedDocumentThumbHelper() {
    }

    public static ThumbPlan resolveForMessage(MessageObject messageObject, TLRPC.Document document, int currentAccount) {
        if (messageObject == null) {
            return new ThumbPlan(false, false, false, null, null, null, null, false);
        }
        TLRPC.Document originalDocument = MessageObject.getDocument(messageObject.messageOwner);
        TLRPC.Document effectiveDocument = document != null ? document : originalDocument;
        boolean isVideo = isVideoMessage(messageObject, effectiveDocument, originalDocument);

        String localVideoPath = null;
        String cachedQualityThumbPath = null;
        if (isVideo) {
            localVideoPath = findLocalVideoPath(messageObject, effectiveDocument, originalDocument, currentAccount);
            if (localVideoPath == null) {
                cachedQualityThumbPath = findCachedQualityThumbPath(effectiveDocument, originalDocument, currentAccount);
            }
        }

        return resolveThumbPlan(
                isVideo,
                messageObject.getVideoCover(),
                messageObject.photoThumbs,
                messageObject.photoThumbsObject,
                originalDocument,
                effectiveDocument,
                messageObject.strippedThumb != null,
                localVideoPath,
                cachedQualityThumbPath,
                FileLoader::getClosestPhotoSizeWithSize
        );
    }

    public static ThumbPlan resolveThumbPlan(
            boolean isVideo,
            TLRPC.Photo videoCover,
            ArrayList<TLRPC.PhotoSize> photoThumbs,
            TLObject photoThumbsObject,
            TLRPC.Document originalDocument,
            TLRPC.Document document,
            boolean hasStrippedThumb,
            String localVideoPath,
            String cachedQualityThumbPath,
            PhotoSizeSelector selector
    ) {
        PhotoSizeSelector sizeSelector = selector != null ? selector : SharedDocumentThumbHelper::selectClosestPhotoSize;

        PickedSource picked = pickFirstUsableSource(
                videoCover,
                photoThumbs,
                photoThumbsObject,
                originalDocument,
                document,
                hasStrippedThumb,
                sizeSelector
        );

        TLRPC.PhotoSize bigThumb = picked != null ? picked.bigThumb : null;
        TLRPC.PhotoSize smallThumb = picked != null ? picked.smallThumb : null;
        TLObject thumbOwner = picked != null ? picked.owner : null;
        boolean useMessageStrippedThumb = picked != null && picked.useMessageStrippedThumb;

        if (smallThumb == null && bigThumb == null) {
            if (isVideo && !isEmpty(localVideoPath)) {
                return new ThumbPlan(true, false, false, null, null, null, "vthumb://0:" + localVideoPath, false);
            }
            if (isVideo && !isEmpty(cachedQualityThumbPath)) {
                return new ThumbPlan(true, false, false, null, null, null, cachedQualityThumbPath, hasStrippedThumb);
            }
            return new ThumbPlan(false, false, false, null, null, null, null, false);
        }

        if (bigThumb == null) {
            if (isVideo && !isEmpty(localVideoPath)) {
                return new ThumbPlan(true, false, false, null, smallThumb, thumbOwner, "vthumb://0:" + localVideoPath, useMessageStrippedThumb);
            }
            if (isVideo && !isEmpty(cachedQualityThumbPath)) {
                return new ThumbPlan(true, false, false, null, smallThumb, thumbOwner, cachedQualityThumbPath, useMessageStrippedThumb);
            }
            return new ThumbPlan(true, true, true, null, smallThumb, thumbOwner, null, useMessageStrippedThumb);
        }

        return new ThumbPlan(true, false, false, bigThumb, smallThumb, thumbOwner, null, useMessageStrippedThumb);
    }

    private static final class PickedSource {
        final TLRPC.PhotoSize bigThumb;
        final TLRPC.PhotoSize smallThumb;
        final TLObject owner;
        final boolean useMessageStrippedThumb;

        PickedSource(TLRPC.PhotoSize bigThumb, TLRPC.PhotoSize smallThumb, TLObject owner, boolean useMessageStrippedThumb) {
            this.bigThumb = bigThumb;
            this.smallThumb = smallThumb;
            this.owner = owner;
            this.useMessageStrippedThumb = useMessageStrippedThumb;
        }
    }

    private static PickedSource pickFirstUsableSource(
            TLRPC.Photo videoCover,
            ArrayList<TLRPC.PhotoSize> photoThumbs,
            TLObject photoThumbsObject,
            TLRPC.Document originalDocument,
            TLRPC.Document document,
            boolean hasStrippedThumb,
            PhotoSizeSelector selector
    ) {
        if (videoCover != null) {
            PickedSource picked = tryPickFromSizes(videoCover.sizes, videoCover, hasStrippedThumb, true, selector);
            if (picked != null) {
                return picked;
            }
        }

        if (photoThumbs != null && !photoThumbs.isEmpty()) {
            TLObject owner = photoThumbsObject != null ? photoThumbsObject : (originalDocument != null ? originalDocument : document);
            if (owner != null) {
                PickedSource picked = tryPickFromSizes(photoThumbs, owner, hasStrippedThumb, videoCover != null, selector);
                if (picked != null) {
                    return picked;
                }
            }
        }

        if (originalDocument != null && originalDocument != document) {
            boolean strippedMatches = hasStrippedThumb && (photoThumbsObject == null || photoThumbsObject == originalDocument);
            PickedSource picked = tryPickFromSizes(originalDocument.thumbs, originalDocument, strippedMatches, false, selector);
            if (picked != null) {
                return picked;
            }
        }

        if (document != null) {
            boolean strippedMatches = hasStrippedThumb && (photoThumbsObject == document || originalDocument == document || photoThumbsObject == null);
            return tryPickFromSizes(document.thumbs, document, strippedMatches, false, selector);
        }

        return null;
    }

    private static PickedSource tryPickFromSizes(
            ArrayList<TLRPC.PhotoSize> sizes,
            TLObject owner,
            boolean useStrippedThumb,
            boolean isVideoCover,
            PhotoSizeSelector selector
    ) {
        if (sizes == null || sizes.isEmpty() || owner == null) {
            return null;
        }
        TLRPC.PhotoSize big = selector.select(sizes, 320);
        TLRPC.PhotoSize small = selector.select(sizes, 40);
        if (big instanceof TLRPC.TL_photoSizeEmpty || big instanceof TLRPC.TL_photoPathSize) {
            big = null;
        }
        if (small instanceof TLRPC.TL_photoSizeEmpty || small instanceof TLRPC.TL_photoPathSize) {
            small = null;
        }
        if (small == null && big == null) {
            return null;
        }
        if (small == null) {
            small = big;
        }
        if (small == big) {
            if (isSmallOrStripped(big) && !isVideoCover) {
                big = null;
            } else if (big instanceof TLRPC.TL_photoStrippedSize) {
                big = null;
            } else {
                small = null;
            }
        }
        return new PickedSource(big, small, owner, useStrippedThumb);
    }

    private static boolean isSmallOrStripped(TLRPC.PhotoSize size) {
        if (size == null || size instanceof TLRPC.TL_photoStrippedSize) {
            return true;
        }
        int maxDim = Math.max(size.w, size.h);
        return maxDim > 0 && maxDim < 100;
    }

    public static TLRPC.PhotoSize selectClosestPhotoSize(ArrayList<TLRPC.PhotoSize> sizes, int side) {
        if (sizes == null || sizes.isEmpty()) {
            return null;
        }
        int lastSide = 0;
        TLRPC.PhotoSize lastObject = null;
        for (int i = 0; i < sizes.size(); i++) {
            TLRPC.PhotoSize obj = sizes.get(i);
            if (obj == null || obj instanceof TLRPC.TL_photoSizeEmpty || obj instanceof TLRPC.TL_photoPathSize) {
                continue;
            }
            int currentSide = obj.h >= obj.w ? obj.h : obj.w;
            if (lastObject == null
                    || (side > 100 && lastObject.location != null && lastObject.location.dc_id == Integer.MIN_VALUE)
                    || obj instanceof TLRPC.TL_photoCachedSize
                    || (side > lastSide && currentSide <= side && lastSide < currentSide)
                    || (lastSide > side && currentSide < lastSide)) {
                lastObject = obj;
                lastSide = currentSide;
            }
        }
        return lastObject;
    }

    public static boolean isVideoMime(String mimeType) {
        return mimeType != null && mimeType.toLowerCase(Locale.US).startsWith("video/");
    }

    private static boolean isVideoMessage(MessageObject messageObject, TLRPC.Document document, TLRPC.Document originalDocument) {
        if (messageObject.isSticker() || messageObject.isAnimatedEmoji()) {
            return false;
        }
        if (document != null && (MessageObject.isStickerDocument(document) || MessageObject.isAnimatedStickerDocument(document, true))) {
            return false;
        }
        if (originalDocument != null && (MessageObject.isStickerDocument(originalDocument) || MessageObject.isAnimatedStickerDocument(originalDocument, true))) {
            return false;
        }
        return messageObject.isVideo()
                || (document != null && (MessageObject.isVideoDocument(document) || isVideoMime(document.mime_type)))
                || (originalDocument != null && (MessageObject.isVideoDocument(originalDocument) || isVideoMime(originalDocument.mime_type)));
    }

    private static String findLocalVideoPath(MessageObject messageObject, TLRPC.Document document, TLRPC.Document originalDocument, int currentAccount) {
        if (messageObject.messageOwner != null && !isEmpty(messageObject.messageOwner.attachPath)) {
            File attachFile = new File(messageObject.messageOwner.attachPath);
            if (isNonEmptyFile(attachFile)) {
                return attachFile.getAbsolutePath();
            }
        }
        String cachedUriPath = pathFromVideoUri(messageObject.cachedQuality);
        if (cachedUriPath != null) {
            return cachedUriPath;
        }
        String highestUriPath = pathFromVideoUri(messageObject.highestQuality);
        if (highestUriPath != null) {
            return highestUriPath;
        }
        FileLoader fileLoader = FileLoader.getInstance(currentAccount);
        if (messageObject.messageOwner != null) {
            File messagePath = fileLoader.getPathToMessage(messageObject.messageOwner, false);
            if (isNonEmptyFile(messagePath)) {
                return messagePath.getAbsolutePath();
            }
        }
        String docPath = findExistingDocumentFile(fileLoader, document);
        if (docPath != null) {
            return docPath;
        }
        if (originalDocument != null && originalDocument != document) {
            String originalPath = findExistingDocumentFile(fileLoader, originalDocument);
            if (originalPath != null) {
                return originalPath;
            }
        }
        if (messageObject.messageOwner != null && messageObject.messageOwner.media != null && messageObject.messageOwner.media.alt_documents != null) {
            ArrayList<TLRPC.Document> altDocs = messageObject.messageOwner.media.alt_documents;
            for (int i = 0; i < altDocs.size(); i++) {
                TLRPC.Document altDoc = altDocs.get(i);
                if (altDoc == null || altDoc == document || altDoc == originalDocument) {
                    continue;
                }
                if (!MessageObject.isVideoDocument(altDoc) && !isVideoMime(altDoc.mime_type)) {
                    continue;
                }
                String altPath = findExistingDocumentFile(fileLoader, altDoc);
                if (altPath != null) {
                    return altPath;
                }
            }
        }
        return null;
    }

    private static String pathFromVideoUri(VideoPlayer.VideoUri videoUri) {
        if (videoUri == null || !videoUri.isCached() || videoUri.uri == null) {
            return null;
        }
        Uri uri = videoUri.uri;
        String path = uri.getPath();
        if (isEmpty(path)) {
            return null;
        }
        File file = new File(path);
        return isNonEmptyFile(file) ? file.getAbsolutePath() : null;
    }

    private static String findExistingDocumentFile(FileLoader fileLoader, TLRPC.Document document) {
        if (fileLoader == null || document == null) {
            return null;
        }
        if (!isEmpty(document.localPath)) {
            File localFile = new File(document.localPath);
            if (isNonEmptyFile(localFile)) {
                return localFile.getAbsolutePath();
            }
        }
        File normal = fileLoader.getPathToAttach(document, null, false, false);
        if (isNonEmptyFile(normal)) {
            return normal.getAbsolutePath();
        }
        File cached = fileLoader.getPathToAttach(document, null, true, false);
        if (isNonEmptyFile(cached)) {
            return cached.getAbsolutePath();
        }
        return null;
    }

    private static String findCachedQualityThumbPath(TLRPC.Document document, TLRPC.Document originalDocument, int currentAccount) {
        File cacheDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE);
        if (cacheDir == null) {
            return null;
        }
        String path = checkQualityThumbInDir(cacheDir, document);
        if (path != null) {
            return path;
        }
        if (originalDocument != null && originalDocument != document) {
            return checkQualityThumbInDir(cacheDir, originalDocument);
        }
        return null;
    }

    private static String checkQualityThumbInDir(File cacheDir, TLRPC.Document doc) {
        if (doc == null || doc.dc_id == 0 || doc.id == 0) {
            return null;
        }
        File qFile = new File(cacheDir, "q_" + doc.dc_id + "_" + doc.id + ".jpg");
        return isNonEmptyFile(qFile) ? qFile.getAbsolutePath() : null;
    }

    private static boolean isNonEmptyFile(File file) {
        return file != null && file.exists() && file.length() > 0;
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }
}
