package com.inception.volume.api.controller;

import com.inception.volume.api.dto.TopDrop;
import com.inception.volume.api.dto.VolumeDelta;
import com.inception.volume.api.dto.VolumeSeries;
import com.inception.volume.api.service.VolumeQueryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class VolumeController {

    private final VolumeQueryService service;

    public VolumeController(VolumeQueryService service) {
        this.service = service;
    }

    @GetMapping("/volumes")
    public VolumeSeries volumes(@RequestParam(required = false) String provider,
                                @RequestParam(required = false) String source,
                                @RequestParam(required = false) String mediaType,
                                @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                @RequestParam(defaultValue = "hour") String granularity) {
        return service.series(provider, source, mediaType, from, to, granularity);
    }

    @GetMapping("/volumes/delta")
    public VolumeDelta delta(@RequestParam(required = false) String provider,
                             @RequestParam(required = false) String source,
                             @RequestParam(required = false) String mediaType,
                             @RequestParam(defaultValue = "day") String window,
                             @RequestParam(defaultValue = "previous") String compareTo) {
        return service.delta(provider, source, mediaType, window, compareTo);
    }

    @GetMapping("/volumes/top-drops")
    public List<TopDrop> topDrops(@RequestParam(defaultValue = "24h") String window,
                                  @RequestParam(defaultValue = "10") int limit) {
        return service.topDrops(window, limit);
    }
}
