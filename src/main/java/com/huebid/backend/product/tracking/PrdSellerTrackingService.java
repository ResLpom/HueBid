package com.huebid.backend.product.tracking;

import com.huebid.backend.product.draft.PrdApiException;
import com.huebid.backend.product.draft.SellerEligibility;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrdSellerTrackingService {
    private final SellerEligibility sellerEligibility;
    private final PrdSellerTrackingRepository repository;

    public PrdSellerTrackingService(SellerEligibility sellerEligibility,
                                    PrdSellerTrackingRepository repository) {
        this.sellerEligibility = sellerEligibility;
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PrdSellerTrackingDto.Page<PrdSellerTrackingDto.Summary> list(
            long sellerId, int page, int size, String statusRaw) {
        sellerEligibility.requireEligible(sellerId);
        String status;
        try {
            PrdSellerTrackingRules.page(page, size);
            status = PrdSellerTrackingRules.filter(statusRaw);
        } catch (IllegalArgumentException ex) {
            throw new PrdApiException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
        long total = repository.count(sellerId, status);
        var content = total == 0 ? java.util.List.<PrdSellerTrackingDto.Summary>of()
                : repository.list(sellerId, status, (long) page * size, size);
        return new PrdSellerTrackingDto.Page<>(content, page, size, total,
                (total + size - 1) / size, content.isEmpty());
    }

    @Transactional(readOnly = true)
    public PrdSellerTrackingDto.Detail detail(long sellerId, long requestId) {
        sellerEligibility.requireEligible(sellerId);
        if (requestId <= 0)
            throw new PrdApiException(HttpStatus.NOT_FOUND, "Khong tim thay yeu cau cua ban");
        var summary = repository.findOwned(sellerId, requestId)
                .orElseThrow(() -> new PrdApiException(HttpStatus.NOT_FOUND,
                        "Khong tim thay yeu cau cua ban"));
        return new PrdSellerTrackingDto.Detail(summary, repository.history(requestId));
    }

    @Transactional(readOnly = true)
    public PrdSellerTrackingDto.Page<PrdSellerTrackingDto.Event> events(
            long sellerId, int page, int size) {
        sellerEligibility.requireEligible(sellerId);
        try { PrdSellerTrackingRules.page(page, size); }
        catch (IllegalArgumentException ex) {
            throw new PrdApiException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
        long total = repository.countEvents(sellerId);
        var content = total == 0 ? java.util.List.<PrdSellerTrackingDto.Event>of()
                : repository.events(sellerId, (long) page * size, size);
        return new PrdSellerTrackingDto.Page<>(content, page, size, total,
                (total + size - 1) / size, content.isEmpty());
    }
}
