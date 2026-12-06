import './RealMap.css'
import 'leaflet/dist/leaflet.css';
import { MapContainer, TileLayer, Marker, Popup, useMap } from 'react-leaflet';
import { PinStatus } from '../App';
import markerImage from '../assets/marker.png'
import MapInteractions from './MapInteractions';


function RealMap({pinMarkerStatus}) {
    let interactable = pinMarkerStatus !== PinStatus.PICKED;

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

                <MapInteractions enabled={interactable}/>

                <Marker position={[52.2297, 21.0122]}>
                    <Popup>Warsaw</Popup>
                </Marker>
            </MapContainer>

            {pinMarkerStatus !== PinStatus.UP && <img 
                className="center-marker"
                src={markerImage}
            />}
        </div>
    )
}

export default RealMap;