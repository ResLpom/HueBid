package com.huebid.backend.product.tracking;

import com.huebid.backend.product.draft.PrdApiException;
import com.huebid.backend.product.draft.SellerEligibility;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PrdSellerTrackingServiceTest {
    private final SellerEligibility eligible = mock(SellerEligibility.class);
    private final PrdSellerTrackingRepository repo = mock(PrdSellerTrackingRepository.class);
    private final PrdSellerTrackingService service = new PrdSellerTrackingService(eligible, repo);

    @Test void sellerCanSeeOnlyOwnReview() {
        when(repo.findOwned(10002L, 7L)).thenReturn(Optional.empty());
        PrdApiException ex = assertThrows(PrdApiException.class,
                () -> service.detail(10002L, 7L));
        assertEquals(HttpStatus.NOT_FOUND, ex.status());
        verify(repo, never()).history(anyLong());
    }

    @Test void sellerReceivesOwnHistory() {
        var summary = new PrdSellerTrackingDto.Summary(7, 1, "Binh gom", "APPROVED", true,
                null, null, null);
        when(repo.findOwned(10002L, 7L)).thenReturn(Optional.of(summary));
        when(repo.history(7L)).thenReturn(List.of(new PrdSellerTrackingDto.History(
                1L, "APPROVE", "Da duyet", null)));
        var detail = service.detail(10002L, 7L);
        assertEquals(7L, detail.yeuCau().maYeuCau());
        assertEquals(1, detail.lichSu().size());
    }

    @Test void invalidStatusRejectedBeforeSql() {
        assertThrows(PrdApiException.class,
                () -> service.list(10002L, 0, 20, "INVALID"));
        verifyNoInteractions(repo);
    }
}
