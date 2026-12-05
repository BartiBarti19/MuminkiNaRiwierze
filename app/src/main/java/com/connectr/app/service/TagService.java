package com.connectr.app.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RequestBody;
import com.connectr.app.entity.Tag;

import com.connectr.app.repository.TagRepository;

@Service 
public class TagService {
    
    private final TagRepository tagRepository;

    public TagService(TagRepository tagRepository) {
        this.tagRepository = tagRepository;
    }

    public List<Tag> getAllTags()
    {
        return tagRepository.findAll();
    }

    public Tag createTag(Tag new_tag)
    {
        Tag tag = new Tag();

        tag.setName(new_tag.getName());
        tag.setDescription(new_tag.getDescription());
        tag.setCreatedAt(new_tag.getCreatedAt());
        tag.setPosition(new_tag.getPosition());
        tag.setVersion(new_tag.getVersion());

        Tag savedTag = tagRepository.save(tag);
        return savedTag;
    }
}
