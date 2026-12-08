package com.timelysync.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.mongodb.client.gridfs.model.GridFSFile;
import com.timelysync.exception.BadRequestException;
import com.timelysync.exception.ResourceNotFoundException;
import com.timelysync.model.Task;

/**
 * Stores task-completion "proof" uploads (images/PDFs) in MongoDB GridFS.
 *
 * Files used to be written to the server's local disk, but free hosting tiers
 * wipe the disk on every restart or deploy, so proofs silently disappeared.
 * GridFS keeps them in the same database as the tasks. Files are only served
 * through GET /api/tasks/{id}/proof, which checks that the task belongs to the
 * caller.
 */
@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/png", "image/jpeg", "image/jpg", "image/webp", "application/pdf");
    private static final List<String> ALLOWED_EXTENSIONS = List.of(".png", ".jpg", ".jpeg", ".webp", ".pdf");

    @Autowired
    private GridFsTemplate gridFsTemplate;

    /** Validates and stores the file, returning its GridFS id. */
    public String store(MultipartFile file, String userId) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("No file was provided");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new BadRequestException("Unsupported file type. Allowed: PNG, JPG, WEBP, PDF");
        }
        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "";
        boolean allowedExtension = ALLOWED_EXTENSIONS.stream()
                .anyMatch(ext -> originalName.toLowerCase().endsWith(ext));
        if (!allowedExtension) {
            throw new BadRequestException("Unsupported file extension");
        }
        try (InputStream in = file.getInputStream()) {
            ObjectId id = gridFsTemplate.store(in, originalName, contentType, new Document("userId", userId));
            return id.toHexString();
        } catch (IOException e) {
            throw new BadRequestException("Failed to read the uploaded file");
        }
    }

    public GridFsResource load(String fileId) {
        GridFSFile file = fileId == null ? null
                : gridFsTemplate.findOne(new Query(Criteria.where("_id").is(new ObjectId(fileId))));
        if (file == null) {
            throw new ResourceNotFoundException("Proof file not found");
        }
        return gridFsTemplate.getResource(file);
    }

    public void deleteForTask(Task task) {
        if (task.getProofFileId() != null) {
            gridFsTemplate.delete(new Query(Criteria.where("_id").is(new ObjectId(task.getProofFileId()))));
        }
    }
}
