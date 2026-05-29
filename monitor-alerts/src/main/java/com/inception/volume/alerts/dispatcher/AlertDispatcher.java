package com.inception.volume.alerts.dispatcher;

import com.inception.volume.alerts.rule.AlertEvent;

public interface AlertDispatcher {
    void dispatch(AlertEvent event);
}
