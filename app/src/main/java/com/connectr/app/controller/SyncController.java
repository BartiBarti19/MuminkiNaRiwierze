package com.connectr.app.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.connectr.app.dto.UploadRequest;
import com.connectr.app.dto.UploadResponse;
import com.connectr.app.entity.Tag;
import com.connectr.app.service.TagService;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;


@RestController
@RequestMapping("/sync")
public class SyncController {
    
    private final TagService tagService;

    public SyncController(TagService tagService) {
        this.tagService = tagService;
    }

    @PostMapping
    @RequestMapping("/upload")
    public UploadResponse upload(@RequestBody UploadRequest request) {
        return tagService.processUpload(request);
    }

    @GetMapping
    @RequestMapping("/download")
    public Tag createTag(@RequestBody new_tag) {       
        return tagService.createTag(new_tag);
    }
    
    
    
}
