import PlaceMarkerButton from './PlaceMarkerButton.jsx';
import './DownBar.css'
import { PinStatus } from '../App.jsx';
import EmergencySelector from './EmergencySelector.jsx';

function DownBar({pinMarkerStatus, setPinMarkerStatus}) {
    var onMarkerClick = () => {
        setPinMarkerStatus(pinMarkerStatus === PinStatus.UP ?
            PinStatus.PLACED :
            PinStatus.UP
        )
    }

    var onSubmitClick = () => {
        if(pinMarkerStatus === PinStatus.PLACED) {
            setPinMarkerStatus(PinStatus.PICKED)
            return
        }

        setPinMarkerStatus(PinStatus.UP)
    }

    return (
        <div className={`${pinMarkerStatus} flex flex-col down-bar`}>
            <div className="flex justify-center items-start">
                <PlaceMarkerButton 
                    pinMarkerStatus={pinMarkerStatus} 
                    onClick={onMarkerClick}
                />
            </div>
            {pinMarkerStatus === PinStatus.PICKED && <div className="emergency-selector smooth-appear flex justify-center items-start">
                <EmergencySelector />
            </div>}
            <div className="down-bar-text flex justify-center items-start">Dodaj znacznik</div>
            <div className="down-bar-subtext flex justify-center items-start">Kliknij, aby zaznaczyć miejsce na mapie</div>
            <button 
                className={`${pinMarkerStatus} add-marker-button`}
                onClick={onSubmitClick}
            >
                dodaj
            </button>
        </div>
    )
}

export default DownBar;