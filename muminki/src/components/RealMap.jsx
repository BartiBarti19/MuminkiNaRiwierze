import './RealMap.css'
import 'leaflet/dist/leaflet.css';
import { MapContainer, TileLayer, Marker, Popup } from 'react-leaflet';

function RealMap() {
    return (
        <MapContainer
            className='realmap'
            center={[52.2297, 21.0122]}
            zoom={16}
            minZoom={15}
            maxZoom={18}
            attributionControl={false}
        >
            <TileLayer
                attribution='&copy; OpenStreetMap contributors'
                url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
            />

            <Marker position={[52.2297, 21.0122]}>
                <Popup>Warsaw</Popup>
            </Marker>
        </MapContainer>
    )
}

export default RealMap;