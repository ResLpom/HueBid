package com.huebid.backend.product.draft;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SellerDraftService {
    private final SellerEligibility eligibility;
    private final SellerDraftRepository repository;

    public SellerDraftService(SellerEligibility eligibility, SellerDraftRepository repository) {
        this.eligibility = eligibility;
        this.repository = repository;
    }

    @Transactional
    public SellerDraftResponse create(long ownerId, SellerDraftRequest request) {
        eligibility.requireEligible(ownerId);
        validate(request);
        long assetId = repository.createAsset(ownerId, request);
        repository.createRequest(assetId, request);
        return repository.findOwned(ownerId, assetId)
                .orElseThrow(() -> new IllegalStateException("Khong doc duoc ban nhap vua tao"));
    }

    @Transactional
    public SellerDraftResponse update(long ownerId, long assetId, SellerDraftRequest request) {
        eligibility.requireEligible(ownerId);
        if (assetId <= 0) throw new PrdApiException(HttpStatus.NOT_FOUND, "Khong tim thay tai san");
        validate(request);
        String status = repository.lockOwnedStatus(ownerId, assetId)
                .orElseThrow(() -> new PrdApiException(HttpStatus.NOT_FOUND, "Khong tim thay tai san cua ban"));
        if (!"DRAFT".equals(status) && !"NEED_SUPPLEMENT".equals(status)) {
            throw new PrdApiException(HttpStatus.CONFLICT, "Trang thai nay khong duoc phep sua tai san");
        }
        repository.updateDraft(ownerId, assetId, request);
        return repository.findOwned(ownerId, assetId)
                .orElseThrow(() -> new IllegalStateException("Khong doc duoc tai san vua sua"));
    }

    @Transactional(readOnly = true)
    public SellerDraftResponse get(long ownerId, long assetId) {
        eligibility.requireEligible(ownerId);
        return repository.findOwned(ownerId, assetId)
                .orElseThrow(() -> new PrdApiException(HttpStatus.NOT_FOUND, "Khong tim thay tai san cua ban"));
    }

    @Transactional(readOnly = true)
    public SellerDraftPage list(long ownerId, int page, int size) {
        eligibility.requireEligible(ownerId);
        if (page < 0 || page > 100000 || size < 1 || size > 50) {
            throw new PrdApiException(HttpStatus.BAD_REQUEST, "page 0..100000, size 1..50");
        }
        long total = repository.countMine(ownerId);
        long offset = (long) page * size;
        List<SellerDraftResponse> content = total == 0 ? List.of() : repository.listMine(ownerId, offset, size);
        return new SellerDraftPage(content, page, size,
                total, (total + size - 1) / size, content.isEmpty());
    }

    private void validate(SellerDraftRequest request) {
        try {
            SellerDraftRules.validate(request);
        } catch (IllegalArgumentException ex) {
            throw new PrdApiException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
        if (!repository.categoryIsActive(request.maDanhMuc())) {
            throw new PrdApiException(HttpStatus.BAD_REQUEST, "Danh muc khong ton tai hoac da bi khoa");
        }
    }
}
