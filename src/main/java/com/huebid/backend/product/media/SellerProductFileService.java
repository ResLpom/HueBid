package com.huebid.backend.product.media;

import com.huebid.backend.product.draft.PrdApiException;
import com.huebid.backend.product.draft.SellerDraftRepository;
import com.huebid.backend.product.draft.SellerEligibility;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.List;

@Service
public class SellerProductFileService {
    public record Download(Path path, String downloadName, long size) {}

    private final SellerEligibility eligibility;
    private final SellerDraftRepository drafts;
    private final SellerProductFileRepository repository;
    private final PrivateProductFileStore store;

    public SellerProductFileService(SellerEligibility eligibility, SellerDraftRepository drafts,
            SellerProductFileRepository repository, PrivateProductFileStore store) {
        this.eligibility = eligibility;
        this.drafts = drafts;
        this.repository = repository;
        this.store = store;
    }

    @Transactional
    public SellerProductFileDto upload(long userId, long assetId,
            String rawKind, int displayOrder, MultipartFile file) {
        eligibility.requireEligible(userId);
        MediaKind kind;
        try { kind = MediaKind.parse(rawKind); }
        catch (IllegalArgumentException ex) { throw new PrdApiException(HttpStatus.BAD_REQUEST, ex.getMessage()); }
        if (displayOrder < 0 || displayOrder > 1000)
            throw new PrdApiException(HttpStatus.BAD_REQUEST, "ThuTuHienThi phai tu 0 den 1000");
        requireEditable(userId, assetId);

        PrivateProductFileStore.Stored saved = store.save(assetId, kind, file);
        try {
            long fileId = repository.insert(assetId, kind, saved, displayOrder);
            if (!TransactionSynchronizationManager.isSynchronizationActive())
                throw new IllegalStateException("Missing transaction synchronization");
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) store.deleteQuietly(saved.key());
                }
            });
            return repository.findOwned(userId, assetId, fileId)
                    .orElseThrow(() -> new IllegalStateException("Khong tim thay file vua luu")).info();
        } catch (RuntimeException ex) {
            // Any failure before transaction synchronization registration.
            store.deleteQuietly(saved.key());
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<SellerProductFileDto> list(long userId, long assetId) {
        eligibility.requireEligible(userId);
        requireOwned(userId, assetId);
        return repository.list(userId, assetId);
    }

    @Transactional(readOnly = true)
    public Download download(long userId, long assetId, long fileId) {
        eligibility.requireEligible(userId);
        requireOwned(userId, assetId);
        var row = repository.findOwned(userId, assetId, fileId)
                .orElseThrow(() -> new PrdApiException(HttpStatus.NOT_FOUND, "Khong tim thay file cua ban"));
        Path path = store.authorizedPath(row.storageKey());
        try {
            return new Download(path, row.info().tenTepGoc(), Files.size(path));
        } catch (IOException ex) {
            throw new PrdApiException(HttpStatus.NOT_FOUND, "Khong the doc file");
        }
    }

    @Transactional
    public void delete(long userId, long assetId, long fileId) {
        eligibility.requireEligible(userId);
        requireEditable(userId, assetId);
        var row = repository.findOwned(userId, assetId, fileId)
                .orElseThrow(() -> new PrdApiException(HttpStatus.NOT_FOUND, "Khong tim thay file cua ban"));
        if (repository.delete(assetId, fileId) != 1)
            throw new PrdApiException(HttpStatus.CONFLICT, "File vua duoc thay doi");
        if (!TransactionSynchronizationManager.isSynchronizationActive())
            throw new IllegalStateException("Missing transaction synchronization");
        // Delete on disk only AFTER SQL commit; a rollback leaves the file intact.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { store.deleteQuietly(row.storageKey()); }
        });
    }

    private void requireOwned(long userId, long assetId) {
        if (assetId <= 0 || drafts.findOwned(userId, assetId).isEmpty())
            throw new PrdApiException(HttpStatus.NOT_FOUND, "Khong tim thay tai san cua ban");
    }

    private void requireEditable(long userId, long assetId) {
        if (assetId <= 0) throw new PrdApiException(HttpStatus.NOT_FOUND, "Khong tim thay tai san cua ban");
        String status = drafts.lockOwnedStatus(userId, assetId)
                .orElseThrow(() -> new PrdApiException(HttpStatus.NOT_FOUND, "Khong tim thay tai san cua ban"));
        if (!"DRAFT".equals(status) && !"NEED_SUPPLEMENT".equals(status))
            throw new PrdApiException(HttpStatus.CONFLICT, "Chi duoc tai/xoa file khi o DRAFT hoac NEED_SUPPLEMENT");
    }
}
