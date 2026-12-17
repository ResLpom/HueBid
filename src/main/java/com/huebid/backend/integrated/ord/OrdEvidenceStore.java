package com.huebid.backend.integrated.ord;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Private storage only: no paths/bytes exposed to public asset APIs. */
@Component
public class OrdEvidenceStore {
    private final Path root;
    public record Stored(String relativePath,String mime) {}
    public OrdEvidenceStore(@Value("${huebid.orders.evidence-root:./data-private/orders}") String path){
        root=Path.of(path).toAbsolutePath().normalize();
    }
    public Stored store(MultipartFile file,String category,long orderId,boolean allowPdf){
        if(file==null||file.isEmpty()||file.getSize()>10*1024*1024)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Evidence file must be non-empty and at most 10 MB");
        if(!"shipment".equals(category)&&!"dispute".equals(category))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid evidence category");
        String mime;String extension;
        try(InputStream input=file.getInputStream()){
            byte[] head=input.readNBytes(8);
            if(head.length>=8&&(head[0]&0xff)==0x89&&head[1]==0x50&&head[2]==0x4e&&head[3]==0x47
                    &&head[4]==0x0d&&head[5]==0x0a&&head[6]==0x1a&&head[7]==0x0a){mime="image/png";extension="png";}
            else if(head.length>=3&&(head[0]&0xff)==0xff&&(head[1]&0xff)==0xd8&&(head[2]&0xff)==0xff){mime="image/jpeg";extension="jpg";}
            else if(allowPdf&&head.length>=4&&head[0]=='%'&&head[1]=='P'&&head[2]=='D'&&head[3]=='F'){
                mime="application/pdf";extension="pdf";
            }else throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Only JPG/PNG or allowed PDF evidence accepted");
        }catch(IOException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Evidence file is unreadable");}
        String relative=category+"/"+orderId+"/"+UUID.randomUUID()+"."+extension;
        Path destination=resolve(relative);
        try{
            Files.createDirectories(destination.getParent());
            try(InputStream input=file.getInputStream()){
                Files.copy(input,destination,StandardCopyOption.REPLACE_EXISTING);
            }
        }catch(IOException ex){
            try{Files.deleteIfExists(destination);}catch(IOException ignored){}
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Could not store evidence");
        }
        if(TransactionSynchronizationManager.isSynchronizationActive()){
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
                @Override public void afterCompletion(int status){
                    if(status!=TransactionSynchronization.STATUS_COMMITTED){
                        try{Files.deleteIfExists(destination);}catch(IOException ignored){}
                    }
                }
            });
        }
        return new Stored(relative,mime);
    }
    private Path resolve(String relative){
        Path resolved=root.resolve(relative).normalize();
        if(!resolved.startsWith(root))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Invalid evidence path");
        return resolved;
    }
    public Resource resource(String relative){
        Path file=resolve(relative);
        if(!Files.isRegularFile(file))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Evidence file unavailable");
        return new FileSystemResource(file);
    }
}
