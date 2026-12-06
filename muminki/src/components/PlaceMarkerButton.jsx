import './PlaceMarkerButton.css'
import plusImage from '../assets/plus.png'
import { PinStatus } from '../App';

function PlaceMarkerButton({pinMarkerStatus, onClick}) {
    let placed = pinMarkerStatus !== PinStatus.UP ? 'placed' : ''

    return (
        <button onClick={onClick} className={`${placed} place-marker-button`}>
            <div className='plus'
            style={{
                mask: `url("${plusImage}") center / contain no-repeat`,
                WebkitMask: `url("${plusImage}") center / contain no-repeat`,
            }}/>
        </button>
    )
}

export default PlaceMarkerButton;
