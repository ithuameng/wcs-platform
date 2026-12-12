package com.warehouse.wcs.controller;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.entity.DirectionEntity;
import com.warehouse.wcs.service.config.DirectionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 任务方向字典管理接口
 */
@RestController
@RequestMapping("/api/directions")
public class DirectionController {
    @Autowired
    private DirectionRegistry directionRegistry;


    private final DirectionService directionService;

    public DirectionController(DirectionService directionService) {
        this.directionService = directionService;
    }

    @GetMapping
    public Map<String, Object> list() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", directionService.listAll());
        return result;
    }

    @GetMapping("/active")
    public Map<String, Object> active() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", directionRegistry.all());
        return result;
    }

    @PostMapping("/save")
    public Map<String, Object> save(@RequestBody DirectionEntity body) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            DirectionEntity saved = directionService.save(body);
            result.put("success", true);
            result.put("data", saved);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    @PostMapping("/toggle/{id}")
    public Map<String, Object> toggle(@PathVariable Long id, @RequestParam boolean enabled) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            directionService.toggle(id, enabled);
            result.put("success", true);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    @PostMapping("/delete/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            directionService.delete(id);
            result.put("success", true);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }
}
