package com.huebid.backend.integrated.ord;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class OrdEvidenceStoreTest {
    @TempDir Path folder;

    @Test void validPngIsStoredPrivately() {
        var store=new OrdEvidenceStore(folder.toString());
        byte[] png={(byte)137,80,78,71,13,10,26,10,0,0,0,0};
        var upload=new MockMultipartFile("evidence","proof.png","image/png",png);
        var saved=store.store(upload,"shipment",3,false);
        assertEquals("image/png",saved.mime());
        assertTrue(saved.relativePath().startsWith("shipment/3/"));
        assertTrue(store.resource(saved.relativePath()).exists());
        assertFalse(saved.relativePath().contains("proof.png"));
    }

    @Test void invalidFileCannotMasqueradeAsPng() {
        var store=new OrdEvidenceStore(folder.toString());
        var upload=new MockMultipartFile("evidence","bad.png","image/png","not an image".getBytes());
        assertThrows(ResponseStatusException.class,()->store.store(upload,"shipment",8,false));
    }

    @Test void shipmentDoesNotAcceptPdf() {
        var store=new OrdEvidenceStore(folder.toString());
        var upload=new MockMultipartFile("evidence","receipt.pdf","application/pdf","%PDF-1.7".getBytes());
        assertThrows(ResponseStatusException.class,()->store.store(upload,"shipment",2,false));
    }

    @Test void disputeCanAcceptPdf() {
        var store=new OrdEvidenceStore(folder.toString());
        var upload=new MockMultipartFile("evidence","receipt.pdf","application/pdf","%PDF-1.7".getBytes());
        assertEquals("application/pdf",store.store(upload,"dispute",2,true).mime());
    }
}
