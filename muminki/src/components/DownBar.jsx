import PlaceMarkerButton from './PlaceMarkerButton.jsx';
import './DownBar.css'
import { PinStatus } from '../App.jsx';

function DownBar({pinMarkerStatus, setPinMarkerStatus}) {
    var onMarkerClick = () => {
        setPinMarkerStatus(pinMarkerStatus === PinStatus.UP ?
            PinStatus.PLACED :
            PinStatus.UP
        )
    }

    let placed = pinMarkerStatus !== PinStatus.UP ? 'placed' : ''

    return (
        <div className={`${pinMarkerStatus} flex flex-col down-bar`}>
            <div className="flex justify-center items-start">
                <PlaceMarkerButton 
                    pinMarkerStatus={pinMarkerStatus} 
                    onClick={onMarkerClick}
                />
            </div>
            <div className="down-bar-text flex justify-center items-start">Dodaj znacznik</div>
            <div className="down-bar-subtext flex justify-center items-start">Kliknij, aby zaznaczyć miejsce na mapie</div>
            <button 
                className={`${placed} add-marker-button`}
                onClick={() => setPinMarkerStatus(PinStatus.PICKED)}
            >
                dodaj
            </button>
        </div>
    )
}

export default DownBar;