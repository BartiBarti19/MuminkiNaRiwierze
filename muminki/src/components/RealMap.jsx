import './RealMap.css'
import 'leaflet/dist/leaflet.css';
import { MapContainer, TileLayer, Marker, Popup } from 'react-leaflet';
import { useState } from 'react';
import { PinStatus } from '../App';


function RealMap({pinMarkerStatus}) {
    return (
        <div className="map-wrapper">
            <MapContainer
                className='real-map'
                center={[52.2297, 21.0122]}
                zoom={18}
                minZoom={17}
                maxZoom={20}
                attributionControl={false}
            >
                <TileLayer
                    attribution='&copy; OpenStreetMap contributors'
                    url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
                    maxZoom={22}
                    maxNativeZoom={19}
                />

                <Marker position={[52.2297, 21.0122]}>
                    <Popup>Warsaw</Popup>
                </Marker>
            </MapContainer>

            {pinMarkerStatus === PinStatus.PLACED && <div className="center-marker">
                📍
            </div>}
        </div>
    )
}

export default RealMap;