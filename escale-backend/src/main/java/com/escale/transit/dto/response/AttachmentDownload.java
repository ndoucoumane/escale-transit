package com.escale.transit.dto.response;

/** Fichier à renvoyer au téléchargement. */
public record AttachmentDownload(String fileName, String contentType, byte[] content) {
}
