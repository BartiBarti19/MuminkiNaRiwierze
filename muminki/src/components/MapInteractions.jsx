import { useMap } from 'react-leaflet';
import { useEffect } from 'react';

function MapInteractions({ enabled }) {
    const map = useMap();

    useEffect(() => {
        const handlers = [
            map.dragging,
            map.scrollWheelZoom,
            map.doubleClickZoom,
            map.touchZoom,
            map.boxZoom,
            map.keyboard
        ];

        handlers.forEach(handler => {
            if (enabled) handler.enable();
            else handler.disable();
        });

        return () => {
            handlers.forEach(handler => handler.enable());
        };
    }, [map, enabled]);

    return null;
}

export default MapInteractions;