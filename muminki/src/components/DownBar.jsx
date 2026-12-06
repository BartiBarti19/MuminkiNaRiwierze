import PlaceMarkerButton from './PlaceMarkerButton.jsx';
import './DownBar.css'

function DownBar({pinMarkerStatus, setPinMarkerStatus}) {
    var onMarkerClick = () => {
        setPinMarkerStatus(!pinMarkerStatus)
    }

    let placed = pinMarkerStatus ? 'placed' : ''

    return (
        <div className={`${placed} flex flex-col down-bar`}>
            <div className="flex justify-center items-start">
                <PlaceMarkerButton 
                    pinMarkerStatus={pinMarkerStatus} 
                    onClick={onMarkerClick}
                />
            </div>
            <div className="down-bar-text flex justify-center items-start">Dodaj znacznik</div>
            <div className="down-bar-subtext flex justify-center items-start">Kliknij, aby zaznaczyć miejsce na mapie</div>
            <button className={`${placed} add-marker-button`}>dodaj</button>
        </div>
    )
}

export default DownBar;