package top.nkbe.niagram.helpers;

import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_iv;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure JVM-testable helpers for collecting message files, temporary download siblings,
 * and determining whether a message or media group owns clearable local files.
 */
public final class MessageFileHelper {

    public static final int MESSAGE_TYPE_FILE = 4;
    public static final int MESSAGE_TYPE_AUDIO = 5;
    public static final int MESSAGE_TYPE_MEDIA = 6;
    public static final int MESSAGE_TYPE_VIDEO_OR_ROUND = 10;
    public static final int MESSAGE_TYPE_FONT = 100;

    private MessageFileHelper() {
    }

    /**
     * Collects all unique non-null {@link TLRPC.Document} instances attached to a message,
     * including standard media, alt_documents, webpage documents, and rich_message documents.
     */
    public static List<TLRPC.Document> collectDocuments(TLRPC.Message message) {
        if (message == null) {
            return Collections.emptyList();
        }
        ArrayList<TLRPC.Document> out = new ArrayList<>();
        Set<TLRPC.Document> seenInstances = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<Long> seenIds = new LinkedHashSet<>();

        if (message.media != null) {
            addUniqueDocument(message.media.document, out, seenInstances, seenIds);
            if (message.media.alt_documents != null) {
                for (TLRPC.Document doc : message.media.alt_documents) {
                    addUniqueDocument(doc, out, seenInstances, seenIds);
                }
            }
            if (message.media.webpage != null) {
                addUniqueDocument(message.media.webpage.document, out, seenInstances, seenIds);
            }
        }
        if (message.rich_message != null && message.rich_message.documents != null) {
            for (TLRPC.Document doc : message.rich_message.documents) {
                addUniqueDocument(doc, out, seenInstances, seenIds);
            }
        }
        return out;
    }

    /**
     * Collects all unique non-null {@link TLRPC.Photo} instances from a message and its rich_message.
     */
    public static List<TLRPC.Photo> collectPhotos(TLRPC.Message message) {
        if (message == null) {
            return Collections.emptyList();
        }
        ArrayList<TLRPC.Photo> out = new ArrayList<>();
        Set<TLRPC.Photo> seenInstances = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<Long> seenIds = new LinkedHashSet<>();

        if (message.media != null) {
            addUniquePhoto(message.media.photo, out, seenInstances, seenIds);
            if (message.media.webpage != null) {
                addUniquePhoto(message.media.webpage.photo, out, seenInstances, seenIds);
            }
        }
        if (message.rich_message != null && message.rich_message.photos != null) {
            for (TLRPC.Photo photo : message.rich_message.photos) {
                addUniquePhoto(photo, out, seenInstances, seenIds);
            }
        }
        return out;
    }

    /**
     * Collects the known FileLoadOperation temp, preload, iv, and partial-parts sibling files
     * inside {@code tempDir} for a document.
     */
    public static void collectDocumentTempFiles(File tempDir, TLRPC.Document document, List<File> out) {
        if (tempDir == null || document == null || out == null) {
            return;
        }
        if (document.dc_id == 0 || document.id == 0) {
            return;
        }
        String prefix = document.dc_id + "_" + document.id;
        addTempFamily(tempDir, prefix, out);
    }

    /**
     * Collects the known FileLoadOperation temp sibling files inside {@code tempDir} for a photo size location.
     */
    public static void collectPhotoLocationTempFiles(File tempDir, TLRPC.FileLocation location, List<File> out) {
        if (tempDir == null || location == null || out == null) {
            return;
        }
        if (location.volume_id != 0 && location.local_id != 0) {
            addTempFamily(tempDir, location.volume_id + "_" + location.local_id, out);
        } else if (location.dc_id != 0 && location.volume_id == 0 && location.local_id == 0) {
            // Standard photo locations always have volume_id and local_id.
        }
    }

    /**
     * Determines whether the "Clear" (delete downloaded file) action should be offered for a message.
     */
    public static boolean hasClearableFile(
        int messageType,
        TLRPC.Message message,
        boolean hasPrimaryDocument,
        long loadedFileSize,
        boolean hasAttachPath,
        boolean hasActiveOrGroupedFiles
    ) {
        if (hasActiveOrGroupedFiles || loadedFileSize > 0 || hasAttachPath) {
            return true;
        }
        List<TLRPC.Document> docs = collectDocuments(message);
        if (!docs.isEmpty()) {
            return true;
        }
        if (message != null && message.rich_message != null) {
            TL_iv.RichMessage rich = message.rich_message;
            if ((rich.documents != null && !rich.documents.isEmpty())
                || (rich.photos != null && !rich.photos.isEmpty())) {
                return true;
            }
        }
        if (messageType == MESSAGE_TYPE_FILE) {
            return hasPrimaryDocument;
        }
        return messageType == MESSAGE_TYPE_AUDIO
            || messageType == MESSAGE_TYPE_MEDIA
            || messageType == MESSAGE_TYPE_VIDEO_OR_ROUND
            || messageType == MESSAGE_TYPE_FONT;
    }

    private static void addTempFamily(File tempDir, String prefix, List<File> out) {
        out.add(new File(tempDir, prefix + ".temp"));
        out.add(new File(tempDir, prefix + ".temp.gz"));
        out.add(new File(tempDir, prefix + ".temp.enc"));
        out.add(new File(tempDir, prefix + "_64.iv"));
        out.add(new File(tempDir, prefix + "_64.iv.enc"));
        out.add(new File(tempDir, prefix + "_64.pt"));
        out.add(new File(tempDir, prefix + "_64.preload"));
    }

    private static void addUniqueDocument(
        TLRPC.Document doc,
        List<TLRPC.Document> out,
        Set<TLRPC.Document> seenInstances,
        Set<Long> seenIds
    ) {
        if (doc == null) {
            return;
        }
        if (seenInstances.contains(doc)) {
            return;
        }
        if (doc.id != 0 && !seenIds.add(doc.id)) {
            return;
        }
        seenInstances.add(doc);
        out.add(doc);
    }

    private static void addUniquePhoto(
        TLRPC.Photo photo,
        List<TLRPC.Photo> out,
        Set<TLRPC.Photo> seenInstances,
        Set<Long> seenIds
    ) {
        if (photo == null) {
            return;
        }
        if (seenInstances.contains(photo)) {
            return;
        }
        if (photo.id != 0 && !seenIds.add(photo.id)) {
            return;
        }
        seenInstances.add(photo);
        out.add(photo);
    }
}
