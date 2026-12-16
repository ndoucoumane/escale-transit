package com.escale.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.transit.entity.BillOfLading;
import com.escale.transit.entity.DocumentAttachment;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.AttachmentOwnerType;
import com.escale.transit.enums.BillOfLadingType;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.repository.AirWaybillRepository;
import com.escale.transit.repository.BillOfLadingRepository;
import com.escale.transit.repository.CustomsDeclarationRepository;
import com.escale.transit.repository.DocumentAttachmentContentRepository;
import com.escale.transit.repository.DocumentAttachmentRepository;
import com.escale.transit.repository.DossierFeeRepository;
import com.escale.transit.service.DocumentAttachmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Pièces jointes : formats reconnus au contenu, nom assaini, limites, dossier terminé, appartenance. */
class DocumentAttachmentServiceTest {

    private static final byte[] PDF = "%PDF-1.7\n...".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0};

    private final DocumentAttachmentRepository repository = mock(DocumentAttachmentRepository.class);
    private final DocumentAttachmentContentRepository contents = mock(DocumentAttachmentContentRepository.class);
    private final BillOfLadingRepository billsOfLading = mock(BillOfLadingRepository.class);
    private final DocumentAttachmentService service = new DocumentAttachmentService(repository, contents,
            mock(CustomsDeclarationRepository.class), billsOfLading, mock(AirWaybillRepository.class),
            mock(DossierFeeRepository.class));

    private final BillOfLading bl = bl(TransitTestFixtures.dossier(DossierStatus.IN_PROGRESS));
    private final BillOfLading closedBl = bl(TransitTestFixtures.dossier(DossierStatus.CLOSED));

    @BeforeEach
    void setUp() {
        when(billsOfLading.findWithDossierById(bl.getId())).thenReturn(Optional.of(bl));
        when(billsOfLading.findWithDossierById(closedBl.getId())).thenReturn(Optional.of(closedBl));
        when(repository.saveAndFlush(any(DocumentAttachment.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void pdfPngAndJpegAreRecognisedByTheirContentWhateverTheirName() {
        assertThat(service.upload(AttachmentOwnerType.BILL_OF_LADING, bl.getId(), "scan.png", PDF).contentType())
                .isEqualTo("application/pdf");
        assertThat(service.upload(AttachmentOwnerType.BILL_OF_LADING, bl.getId(), "photo", PNG).contentType())
                .isEqualTo("image/png");
        assertThat(service.upload(AttachmentOwnerType.BILL_OF_LADING, bl.getId(), "photo.jpg", JPEG).contentType())
                .isEqualTo("image/jpeg");

        // Un exécutable renommé en .pdf est refusé.
        assertThatThrownBy(() -> service.upload(AttachmentOwnerType.BILL_OF_LADING, bl.getId(), "facture.pdf",
                new byte[] {'M', 'Z', 0, 0}))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("PDF, PNG et JPEG");
        assertThatThrownBy(() -> service.upload(AttachmentOwnerType.BILL_OF_LADING, bl.getId(), "vide.pdf", new byte[0]))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void fileNameLosesItsPathAndControlCharacters() {
        var attachment = service.upload(AttachmentOwnerType.BILL_OF_LADING, bl.getId(),
                "C:\\Users\\awa\\BL\u0000 MEDU.pdf", PDF);
        assertThat(attachment.fileName()).isEqualTo("BL MEDU.pdf");
        assertThat(attachment.sha256()).hasSize(64);
        assertThat(service.upload(AttachmentOwnerType.BILL_OF_LADING, bl.getId(), "  ", JPEG).fileName())
                .isEqualTo("document.jpg");
        assertThat(service.upload(AttachmentOwnerType.BILL_OF_LADING, bl.getId(), "a".repeat(300) + ".pdf", PDF)
                .fileName()).hasSize(255).endsWith(".pdf");
    }

    @Test
    void closedDossierAndFullElementRefuseNewFiles() {
        assertThatThrownBy(() -> service.upload(AttachmentOwnerType.BILL_OF_LADING, closedBl.getId(), "a.pdf", PDF))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);

        when(repository.countByBillOfLadingId(bl.getId())).thenReturn(20L);
        assertThatThrownBy(() -> service.upload(AttachmentOwnerType.BILL_OF_LADING, bl.getId(), "a.pdf", PDF))
                .extracting("errorCode").isEqualTo(TransitErrorCode.ATTACHMENT_LIMIT_REACHED);
        verify(contents, never()).save(any());
    }

    @Test
    void attachmentCanOnlyBeDeletedThroughItsOwnElement() {
        DocumentAttachment attachment = DocumentAttachment.create(AttachmentOwnerType.BILL_OF_LADING, bl.getId(),
                "a.pdf", "application/pdf", 10, "0".repeat(64));
        when(repository.findById(attachment.getId())).thenReturn(Optional.of(attachment));

        assertThatThrownBy(() -> service.delete(AttachmentOwnerType.FEE, bl.getId(), attachment.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.delete(AttachmentOwnerType.BILL_OF_LADING, UUID.randomUUID(),
                attachment.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).delete(any());

        service.delete(AttachmentOwnerType.BILL_OF_LADING, bl.getId(), attachment.getId());
        verify(repository).delete(attachment);
    }

    private static BillOfLading bl(TransitDossier dossier) {
        return BillOfLading.create(dossier, new BillOfLading.BillOfLadingDetails(
                "MEDU1", BillOfLadingType.ORIGINAL, null, null, null, null, null, null, null, null));
    }
}
