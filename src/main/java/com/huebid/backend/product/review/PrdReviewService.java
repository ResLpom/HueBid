package com.huebid.backend.product.review;

import com.huebid.backend.account.service.EkycAdminAuthorization;
import com.huebid.backend.product.draft.PrdApiException;
import com.huebid.backend.product.draft.SellerDraftRepository;
import com.huebid.backend.product.draft.SellerDraftRequest;
import com.huebid.backend.product.draft.SellerDraftResponse;
import com.huebid.backend.product.draft.SellerEligibility;
import com.huebid.backend.product.media.PrivateProductFileStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
public class PrdReviewService {
    public record Download(Path path,String filename,long size) {}
    private final EkycAdminAuthorization adminAuth;
    private final SellerEligibility sellerAuth;
    private final SellerDraftRepository drafts;
    private final PrdReviewRepository repo;
    private final PrivateProductFileStore store;
    private final boolean requireDocuments;

    public PrdReviewService(EkycAdminAuthorization adminAuth,SellerEligibility sellerAuth,
            SellerDraftRepository drafts,PrdReviewRepository repo,PrivateProductFileStore store,
            @Value("${huebid.prd.require-ownership-documents:true}") boolean requireDocuments) {
        this.adminAuth=adminAuth;
        this.sellerAuth=sellerAuth;
        this.drafts=drafts;
        this.repo=repo;
        this.store=store;
        this.requireDocuments=requireDocuments;
    }

    /** Seller status lock synchronizes with PRD-02 edits and PRD-03 uploads. */
    @Transactional
    public SellerDraftResponse submit(long sellerId,long assetId) {
        sellerAuth.requireEligible(sellerId);
        String status=drafts.lockOwnedStatus(sellerId,assetId)
                .orElseThrow(()->new PrdApiException(HttpStatus.NOT_FOUND,"Khong tim thay tai san cua ban"));
        try { PrdReviewRules.requireSubmittableStatus(status); }
        catch (IllegalArgumentException ex) { throw new PrdApiException(HttpStatus.CONFLICT,ex.getMessage()); }
        SellerDraftResponse draft=drafts.findOwned(sellerId,assetId)
                .orElseThrow(()->new PrdApiException(HttpStatus.NOT_FOUND,"Khong tim thay tai san"));
        SellerDraftRequest values=new SellerDraftRequest(
                draft.maDanhMuc(),draft.tenTaiSan(),draft.moTa(),draft.tinhTrangTaiSan(),
                draft.xuatXu(),draft.diaDiemTaiSan(),draft.ghiChuSoHuu(),
                draft.giaKhoiDiem(),draft.giaDuTru(),draft.buocGia(),draft.tienCocDeXuat(),
                draft.thoiGianBatDauDeXuat(),draft.thoiGianKetThucDeXuat());
        var counts=repo.fileStats(assetId);
        try { PrdReviewRules.validateSubmit(values,counts.images(),counts.documents(),requireDocuments); }
        catch (IllegalArgumentException ex) { throw new PrdApiException(HttpStatus.BAD_REQUEST,ex.getMessage()); }
        if (repo.submit(sellerId,assetId)!=1)
            throw new PrdApiException(HttpStatus.CONFLICT,"Yeu cau vua duoc thay doi");
        repo.appendHistory(draft.maYeuCau(),sellerId,
                "NEED_SUPPLEMENT".equals(status)?"RESUBMIT":"SUBMIT",null);
        return drafts.findOwned(sellerId,assetId)
                .orElseThrow(()->new IllegalStateException("Khong doc duoc yeu cau vua gui"));
    }

    @Transactional(readOnly=true)
    public PrdReviewDto.Page queue(long adminId,int page,int size) {
        adminAuth.requireActiveAdmin(adminId);
        if(page<0||page>100000||size<1||size>50)
            throw new PrdApiException(HttpStatus.BAD_REQUEST,"page 0..100000, size 1..50");
        long total=repo.countPending();
        var content=total==0?java.util.List.<PrdReviewDto.Summary>of()
                :repo.pending((long)page*size,size);
        return new PrdReviewDto.Page(content,page,size,total,(total+size-1)/size,content.isEmpty());
    }

    @Transactional(readOnly=true)
    public PrdReviewDto.Detail detail(long adminId,long requestId) {
        adminAuth.requireActiveAdmin(adminId);
        return getDetail(requestId);
    }

    @Transactional(readOnly=true)
    public Download download(long adminId,long requestId,long fileId) {
        adminAuth.requireActiveAdmin(adminId);
        var privateFile=repo.privateFile(requestId,fileId)
                .orElseThrow(()->new PrdApiException(HttpStatus.NOT_FOUND,"Khong tim thay tep trong yeu cau"));
        Path path=store.authorizedPath(privateFile.storageKey());
        try {
            String name=privateFile.originalName()==null||privateFile.originalName().isBlank()
                    ?"document":privateFile.originalName();
            return new Download(path,name,Files.size(path));
        } catch(IOException ex) {
            throw new PrdApiException(HttpStatus.NOT_FOUND,"Khong doc duoc tep ho so");
        }
    }

    @Transactional
    public PrdReviewDto.Detail approve(long adminId,long requestId,PrdReviewDto.Decision body) {
        adminAuth.requireActiveAdmin(adminId);
        String note;
        try { note=PrdReviewRules.approvalNote(body); }
        catch(IllegalArgumentException ex) { throw new PrdApiException(HttpStatus.BAD_REQUEST,ex.getMessage()); }
        var state=requirePendingLocked(requestId);
        var counts=repo.fileStats(state.assetId());
        var asset=getDetail(requestId);
        if (!drafts.categoryIsActive(asset.maDanhMuc()))
            throw new PrdApiException(HttpStatus.CONFLICT,"Danh muc da ngung hoat dong");
        var values=new SellerDraftRequest(asset.maDanhMuc(),asset.tenTaiSan(),asset.moTa(),
                asset.tinhTrangTaiSan(),asset.xuatXu(),asset.diaDiemTaiSan(),asset.ghiChuSoHuu(),
                asset.giaKhoiDiem(),asset.giaDuTru(),asset.buocGia(),asset.tienCocDeXuat(),null,null);
        try { PrdReviewRules.validateSubmit(values,counts.images(),counts.documents(),requireDocuments); }
        catch (IllegalArgumentException ex) {
            throw new PrdApiException(HttpStatus.CONFLICT,"Tai san khong du dieu kien duyet: "+ex.getMessage());
        }
        // Fail closed if a file in the approval set disappeared from private storage.
        for(var file:repo.files(state.assetId())) {
            if("IMAGE".equals(file.loaiTep()) || "DOCUMENT".equals(file.loaiTep()) || "VIDEO".equals(file.loaiTep()) || "APPRAISAL".equals(file.loaiTep())) {
                var privateFile=repo.privateFile(requestId,file.maTepTaiSan())
                        .orElseThrow(()->new PrdApiException(HttpStatus.CONFLICT,"Thieu tep ho so"));
                try { store.authorizedPath(privateFile.storageKey()); }
                catch(PrdApiException ex) { throw new PrdApiException(HttpStatus.CONFLICT,"Tep ho so khong con ton tai"); }
            }
        }
        if(repo.changeState(requestId,adminId,"APPROVED",note)!=1)
            throw new PrdApiException(HttpStatus.CONFLICT,"Yeu cau da duoc ADMIN khac xu ly");
        if(repo.publishAsset(state.assetId())!=1)
            throw new PrdApiException(HttpStatus.CONFLICT,"Tai san khong o trang thai chua cong khai");
        repo.publishMedia(state.assetId());
        repo.appendHistory(requestId,adminId,"APPROVE",note);
        return getDetail(requestId);
    }

    @Transactional
    public PrdReviewDto.Detail supplement(long adminId,long requestId,PrdReviewDto.Reason body) {
        return decide(adminId,requestId,"NEED_SUPPLEMENT","REQUEST_SUPPLEMENT",body);
    }

    @Transactional
    public PrdReviewDto.Detail reject(long adminId,long requestId,PrdReviewDto.Reason body) {
        return decide(adminId,requestId,"REJECTED","REJECT",body);
    }

    private PrdReviewDto.Detail decide(long adminId,long requestId,
            String status,String action,PrdReviewDto.Reason body) {
        adminAuth.requireActiveAdmin(adminId);
        String reason;
        try { reason=PrdReviewRules.requireReason(body==null?null:body.lyDo()); }
        catch(IllegalArgumentException ex) { throw new PrdApiException(HttpStatus.BAD_REQUEST,ex.getMessage()); }
        var state=requirePendingLocked(requestId);
        if(repo.changeState(requestId,adminId,status,reason)!=1)
            throw new PrdApiException(HttpStatus.CONFLICT,"Yeu cau da duoc ADMIN khac xu ly");
        repo.hideAssetAndMedia(state.assetId());
        repo.appendHistory(requestId,adminId,action,reason);
        return getDetail(requestId);
    }

    private PrdReviewRepository.ReviewState requirePendingLocked(long requestId) {
        var state=repo.lockReview(requestId)
                .orElseThrow(()->new PrdApiException(HttpStatus.NOT_FOUND,"Khong tim thay yeu cau"));
        try { PrdReviewRules.requirePending(state.status()); }
        catch(IllegalArgumentException ex) { throw new PrdApiException(HttpStatus.CONFLICT,ex.getMessage()); }
        return state;
    }

    private PrdReviewDto.Detail getDetail(long id) {
        return repo.detail(id)
                .orElseThrow(()->new PrdApiException(HttpStatus.NOT_FOUND,"Khong tim thay yeu cau"));
    }
}
